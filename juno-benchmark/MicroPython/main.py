# MicroPython reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and output
# format. Copy it to the board and reset, for example with mpremote:
#
#   mpremote cp juno-benchmark/MicroPython/main.py :main.py + reset
#
# LED_PIN is the built-in LED's GPIO number (MicroPython numbers GPIOs, not Arduino pins): 48 on the Nano ESP32's
# ESP32-S3, 2 on a classic ESP32 DevKit, as in FlintVN's reference, unless already defined (the Docker runner sets the
# emulated board's LED). The loops write module
# globals, like the volatile fields of the Java version.
import sys
import time
from machine import Pin

ITERATIONS = 10_000_000
TOGGLE_PASSES = 250_000
TOGGLES_PER_PASS = 4
TOGGLE_CYCLES = TOGGLE_PASSES * TOGGLES_PER_PASS
try:
    LED_PIN  # noqa: B018 - the benchmark's Docker runner defines the board's LED ahead of this file
except NameError:
    LED_PIN = 48 if "ESP32S3" in sys.implementation._machine else 2

sink = 0
counter = 0


def for_loop():
    global sink
    for i in range(ITERATIONS):
        sink = i


def while_loop():
    global counter
    counter = 0
    while counter < ITERATIONS:
        counter += 1


def toggle(pin):
    for _ in range(TOGGLE_PASSES):
        pin.on()
        pin.off()
        pin.on()
        pin.off()
        pin.on()
        pin.off()
        pin.on()
        pin.off()


def report(name, count, elapsed, unit):
    print("{} {} {}{}".format(name, count, elapsed, unit))


def main():
    pin = Pin(LED_PIN, Pin.OUT)
    round_number = 0
    while True:
        time.sleep_ms(5_000)
        round_number += 1
        print("MicroPython loop and GPIO benchmark round", round_number)

        start = time.ticks_ms()
        for_loop()
        report("for-loop", ITERATIONS, time.ticks_diff(time.ticks_ms(), start), "ms")

        start = time.ticks_ms()
        while_loop()
        report("while-loop", ITERATIONS, time.ticks_diff(time.ticks_ms(), start), "ms")

        start = time.ticks_us()
        toggle(pin)
        elapsed = time.ticks_diff(time.ticks_us(), start)
        report("gpio-toggle", TOGGLE_CYCLES, elapsed, "us")
        print("gpio-frequency {}Hz".format(TOGGLE_CYCLES * 1_000_000 // max(elapsed, 1)))


main()
