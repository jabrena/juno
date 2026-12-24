// TinyGo reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and output format.
// Build for an ESP32-S3 board, a classic ESP32 board or the UNO R3 (led_*.go picks the LED per chip):
//
//	tinygo build -target=esp32s3-generic -serial=uart -o benchmark.bin .
//	tinygo build -target=esp32-generic -o benchmark.bin .
//	tinygo build -target=arduino -o benchmark.elf .
//
// runtime/volatile keeps LLVM from removing the loops, exactly as the volatile fields do in the Java version.
package main

import (
	"machine"
	"runtime/volatile"
	"time"
)

const (
	iterations     = 10_000_000
	togglePasses   = 250_000
	togglesPerPass = 4
	toggleCycles   = togglePasses * togglesPerPass
)

var (
	sink    volatile.Register32
	counter volatile.Register32
)

func main() {
	led := ledPin
	led.Configure(machine.PinConfig{Mode: machine.PinOutput})
	for round := 1; ; round++ {
		time.Sleep(5 * time.Second)
		println("TinyGo loop and GPIO benchmark round", round)

		start := time.Now()
		forLoop()
		report("for-loop", iterations, time.Since(start).Milliseconds(), "ms")

		start = time.Now()
		whileLoop()
		report("while-loop", iterations, time.Since(start).Milliseconds(), "ms")

		start = time.Now()
		toggle(led)
		elapsed := time.Since(start).Microseconds()
		report("gpio-toggle", toggleCycles, elapsed, "us")
		if elapsed < 1 {
			elapsed = 1
		}
		println("gpio-frequency " + itoa(int64(toggleCycles)*1_000_000/elapsed) + "Hz")
	}
}

func forLoop() {
	for i := uint32(0); i < iterations; i++ {
		sink.Set(i)
	}
}

func whileLoop() {
	counter.Set(0)
	for counter.Get() < iterations {
		counter.Set(counter.Get() + 1)
	}
}

func toggle(led machine.Pin) {
	for pass := 0; pass < togglePasses; pass++ {
		led.High()
		led.Low()
		led.High()
		led.Low()
		led.High()
		led.Low()
		led.High()
		led.Low()
	}
}

func report(name string, count int64, value int64, unit string) {
	println(name + " " + itoa(count) + " " + itoa(value) + unit)
}

// itoa formats without fmt, which is large on a microcontroller.
func itoa(value int64) string {
	if value == 0 {
		return "0"
	}
	negative := value < 0
	if negative {
		value = -value
	}
	var digits [20]byte
	position := len(digits)
	for value > 0 {
		position--
		digits[position] = byte('0' + value%10)
		value /= 10
	}
	if negative {
		position--
		digits[position] = '-'
	}
	return string(digits[position:])
}
