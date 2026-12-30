"""Runs an interpreter's benchmark on Espressif's QEMU, feeding the program through the board's REPL.

Usage (inside juno-benchmark/micropython or juno-benchmark/espruino, with the program at /src):
    python3 /benchmark/run-repl.py <micropython|espruino> <board id> <time limit in seconds>

Boots the interpreter's firmware with its UART on a TCP socket, waits for the prompt, sends the program and copies
the output to stdout until the round's last line ("gpio-frequency"). The board's LED GPIO is defined ahead of the
program (LED_PIN, BENCHMARK_LED_PIN). The QEMU machine, PSRAM, flash size and LED come from boards.sh. MicroPython
runs on every ESP32 chip and, as the .elf of its QEMU port, on the Cortex-M7 and Cortex-M33 machines. Espruino
runs on every ESP32 board, from the Bluetooth-less builds of the espruino image (docker/Dockerfile), consoles on UART0.
"""
import shutil
import socket
import subprocess
import sys
import tempfile
import time

PORT = 5555


class Interpreter:
    def __init__(self, prompt, script, flash_parts, end_markers):
        self.prompt = prompt
        self.script = script
        # The firmware's flash parts per chip ("offset=file"); a chip missing here is not supported.
        self.flash_parts = flash_parts
        self.end_markers = end_markers


MICROPYTHON = Interpreter(b">>> ", "/src/main.py",
                          {"esp32": ["0x1000=/opt/firmware/esp32.bin"],
                           "esp32s3": ["0x0=/opt/firmware/esp32s3.bin"],
                           "esp32p4": ["0x2000=/opt/firmware/esp32p4.bin"]},
                          [b"\x04>", b"Traceback"])
ESPRUINO = Interpreter(b"\n>", "/src/main.js",
                       {"esp32": ["0x1000=/opt/firmware/esp32/bootloader.bin",
                                  "0x8000=/opt/firmware/esp32/partition-table.bin",
                                  "0x10000=/opt/firmware/esp32/espruino-esp32.bin"],
                        "esp32s3": ["0x0=/opt/firmware/esp32s3/bootloader.bin",
                                    "0x8000=/opt/firmware/esp32s3/partition-table.bin",
                                    "0x10000=/opt/firmware/esp32s3/espruino-esp32s3.bin"]},
                       [b"Uncaught", b"ERROR:"])


def board_settings(board):
    """The board's settings from boards.sh, the file every runner sources."""
    names = ["CHIP", "EMULATOR", "MACHINE", "QEMU_ARGS", "TIMER", "FLASH_MIB", "LED_GPIO"]
    script = '. /benchmark/boards.sh && board_settings "$1" && printf "%s\\n" ' + " ".join(
        '"$%s"' % name for name in names)
    values = subprocess.run(["sh", "-c", script, "sh", board], check=True, capture_output=True,
                            text=True).stdout.split("\n")
    return dict(zip(names, values))


def connect(deadline):
    while time.monotonic() < deadline:
        try:
            return socket.create_connection(("127.0.0.1", PORT), timeout=1)
        except OSError:
            time.sleep(0.2)
    raise TimeoutError("QEMU serial socket never opened")


def flash_command(interpreter, settings, directory):
    """QEMU for an ESP32 board, booting the firmware from a flash image."""
    image = directory + "/flash.bin"
    # 16 MiB for every ESP32-S3: MicroPython's flash driver does not start on QEMU's 8 MiB chip.
    size = "16" if interpreter is MICROPYTHON and settings["CHIP"] == "esp32s3" else settings["FLASH_MIB"]
    subprocess.run([sys.executable, "/benchmark/pad-flash.py", image, size]
                   + interpreter.flash_parts[settings["CHIP"]], check=True)
    # The board's PSRAM, as QEMU_ARGS in boards.sh.
    return ([settings["EMULATOR"], "-machine", settings["MACHINE"]] + settings["QEMU_ARGS"].split()
            + ["-global", "driver=%s,property=wdt_disable,value=true" % settings["TIMER"],
               "-drive", "file=%s,if=mtd,format=raw" % image])


def arm_command(settings):
    """QEMU for a Cortex-M board, with run-qemu-arm.sh's clock: 16 ns per instruction."""
    return ["qemu-system-arm", "-M", settings["MACHINE"], "-icount", "shift=4,align=off,sleep=off",
            "-semihosting-config", "enable=on,target=native", "-kernel", "/opt/firmware/%s.elf" % settings["MACHINE"]]


def read_until(connection, marker, deadline, end_markers=(), interrupt_on=None):
    """Reads and echoes the UART until marker arrives; fails at once when the program reports its end or an error."""
    received = b""
    while marker not in received:
        if time.monotonic() > deadline:
            raise TimeoutError("timed out waiting for %r" % marker)
        try:
            chunk = connection.recv(4096)
        except socket.timeout:
            continue
        if not chunk:
            raise ConnectionError("QEMU closed the serial port")
        sys.stdout.write(chunk.decode("utf-8", "replace").replace("\x04", "<EOT>"))
        sys.stdout.flush()
        received += chunk
        if interrupt_on is not None and interrupt_on in received:
            connection.sendall(b"\x03")
            interrupt_on = None
        for end in end_markers:
            if end in received:
                raise RuntimeError("the program stopped (%r) before %r" % (end, marker))
    return received


def send_slowly(connection, data, chunk, pause):
    # Small chunks with a pause: neither REPL has flow control, and a lost byte leaves it waiting silently.
    for offset in range(0, len(data), chunk):
        connection.sendall(data[offset:offset + chunk])
        time.sleep(pause)


def run_micropython(connection, led, deadline):
    connection.sendall(b"\r\x03\x03\x01")
    read_until(connection, b"raw REPL; CTRL-B to exit\r\n>", time.monotonic() + 30)
    with open(MICROPYTHON.script, "rb") as source:
        code = b"LED_PIN = %d\n" % led + source.read()
    print("\n[run-repl] sending main.py (%d bytes)" % len(code), flush=True)
    send_slowly(connection, code, 64, 0.05)
    connection.sendall(b"\x04")
    read_until(connection, b"OK", time.monotonic() + 60)
    print("\n[run-repl] main.py accepted, running", flush=True)
    read_until(connection, b"gpio-frequency", deadline, MICROPYTHON.end_markers)


def run_espruino(connection, led, deadline):
    # Ctrl-C clears the input line; echo(0) stops the console echoing the program back.
    connection.sendall(b"\x03")
    time.sleep(0.5)
    connection.sendall(b"echo(0);\n")
    time.sleep(0.5)
    with open(ESPRUINO.script, "rb") as source:
        code = b"var BENCHMARK_LED_PIN = %d;\n" % led + source.read()
    print("\n[run-repl] sending main.js (%d bytes)" % len(code), flush=True)
    for line in code.splitlines():
        send_slowly(connection, line + b"\n", 32, 0.03)
    print("\n[run-repl] main.js sent, running", flush=True)
    read_until(connection, b"gpio-frequency", deadline, ESPRUINO.end_markers)


def main():
    language, board, limit = sys.argv[1], sys.argv[2], int(sys.argv[3])
    interpreter = {"micropython": MICROPYTHON, "espruino": ESPRUINO}[language]
    settings = board_settings(board)
    arm = interpreter is MICROPYTHON and settings["CHIP"] == "arm"
    if not arm and settings["CHIP"] not in interpreter.flash_parts:
        print("run-repl.py: no %s firmware for %s (%s)" % (language, board, settings["CHIP"]), file=sys.stderr)
        return 2
    # The Cortex-M boards keep their pins in memory: any number does.
    led = int(settings["LED_GPIO"] or 13)
    deadline = time.monotonic() + limit
    directory = tempfile.mkdtemp()
    command = arm_command(settings) if arm else flash_command(interpreter, settings, directory)
    qemu = subprocess.Popen(command + ["-display", "none", "-monitor", "none",
                                       "-serial", "tcp:127.0.0.1:%d,server=on,wait=on" % PORT])
    try:
        connection = connect(time.monotonic() + 30)
        # On QEMU's ESP32-S3 the empty file system reads as a corrupted one, whose message repeats until Ctrl-C.
        read_until(connection, interpreter.prompt, time.monotonic() + 120, interrupt_on=b"filesystem appears")
        print("\n[run-repl] prompt reached", flush=True)
        if interpreter is MICROPYTHON:
            run_micropython(connection, led, deadline)
        else:
            run_espruino(connection, led, deadline)
        read_until(connection, b"\n", deadline)
        return 0
    except (TimeoutError, ConnectionError, RuntimeError) as failure:
        print("run-repl.py: %s" % failure, file=sys.stderr)
        return 1
    finally:
        qemu.kill()
        qemu.wait()
        shutil.rmtree(directory, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
