"""Runs the MicroPython benchmark on Espressif's QEMU classic ESP32 machine.

Usage (inside juno-benchmark/micropython, with juno-benchmark/MicroPython mounted at /src):
    python3 /harness/run-micropython.py [time limit in seconds]

Boots the MicroPython firmware with its UART on a TCP socket, waits for the REPL prompt, sends main.py through the raw
REPL (Ctrl-A, the source, Ctrl-D) and copies the output to stdout until the round's last line ("gpio-frequency").
The firmware goes at 0x1000, where the classic ESP32's boot ROM loads the bootloader, in a 4 MiB flash image;
MicroPython formats its filesystem on first boot. The ESP32-S3 builds are not used: their REPL is on native USB, which
QEMU does not model.
"""
import shutil
import socket
import subprocess
import sys
import tempfile
import time

FIRMWARE = "/harness/micropython.bin"
SCRIPT = "/src/main.py"
PORT = 5555
FLASH_BYTES = 4 * 1024 * 1024
BOOTLOADER_OFFSET = 0x1000


def flash_image(directory):
    image = directory + "/flash.bin"
    with open(FIRMWARE, "rb") as source:
        firmware = source.read()
    with open(image, "wb") as target:
        padding = FLASH_BYTES - BOOTLOADER_OFFSET - len(firmware)
        target.write(b"\xff" * BOOTLOADER_OFFSET + firmware + b"\xff" * padding)
    return image


def connect(deadline):
    while time.monotonic() < deadline:
        try:
            return socket.create_connection(("127.0.0.1", PORT), timeout=1)
        except OSError:
            time.sleep(0.2)
    raise TimeoutError("QEMU serial socket never opened")


def read_until(connection, marker, deadline, echo):
    received = b""
    while marker not in received:
        if time.monotonic() > deadline:
            raise TimeoutError("timed out waiting for %r; got %r" % (marker, received[-400:]))
        try:
            chunk = connection.recv(4096)
        except socket.timeout:
            continue
        if not chunk:
            raise ConnectionError("QEMU closed the serial port; got %r" % received[-400:])
        if echo:
            sys.stdout.write(chunk.decode("utf-8", "replace"))
            sys.stdout.flush()
        received += chunk
    return received


def main():
    limit = int(sys.argv[1]) if len(sys.argv) > 1 else 3600
    deadline = time.monotonic() + limit
    directory = tempfile.mkdtemp()
    qemu = subprocess.Popen(["qemu-system-xtensa", "-machine", "esp32", "-display", "none", "-monitor", "none",
                             "-serial", "tcp:127.0.0.1:%d,server=on,wait=on" % PORT,
                             "-global", "driver=timer.esp32.timg,property=wdt_disable,value=true",
                             "-drive", "file=%s,if=mtd,format=raw" % flash_image(directory)])
    try:
        connection = connect(time.monotonic() + 30)
        read_until(connection, b">>> ", time.monotonic() + 120, echo=True)
        connection.sendall(b"\r\x03\x03\x01")
        read_until(connection, b"raw REPL; CTRL-B to exit\r\n>", time.monotonic() + 30, echo=False)
        with open(SCRIPT, "rb") as source:
            code = source.read()
        for offset in range(0, len(code), 256):
            connection.sendall(code[offset:offset + 256])
            time.sleep(0.01)
        connection.sendall(b"\x04")
        read_until(connection, b"OK", time.monotonic() + 30, echo=False)
        print()
        read_until(connection, b"gpio-frequency", deadline, echo=True)
        read_until(connection, b"\n", deadline, echo=True)
        return 0
    except (TimeoutError, ConnectionError) as failure:
        print("run-micropython.py: %s" % failure, file=sys.stderr)
        return 1
    finally:
        qemu.kill()
        qemu.wait()
        shutil.rmtree(directory, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
