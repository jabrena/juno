//go:build cortexm && mps2

package runtime

// QEMU's MPS2 machines, for the benchmark only: TinyGo has no target for them. The clock is the FPGAIO block's counter,
// one tick per microsecond, as in the emulated Arduino platform the C++ and Juno sketches build for
// (juno-compiler/src/test/docker/qemu/platform/cores/emulator).

import (
	"runtime/volatile"
	"unsafe"
)

var (
	clockCounter = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2FPGAIO + 0x18)))
	clockScale   = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2FPGAIO + 0x1C)))

	clockLast  uint32
	clockWraps uint32
)

//export Reset_Handler
func main() {
	preinit()
	clockScale.Set(mps2Frequency/1_000_000 - 1)
	// Each chip's runtime starts its own console: with the UART's transmitter off, the first print waits forever.
	initStdio()
	run()
	exit(0)
}

// ticks returns microseconds. The counter wraps every 71 minutes.
func ticks() timeUnit {
	now := clockCounter.Get()
	if now < clockLast {
		clockWraps++
	}
	clockLast = now
	return timeUnit(uint64(clockWraps)<<32 | uint64(now))
}

func ticksToNanoseconds(ticks timeUnit) int64 { return int64(ticks) * 1000 }

func nanosecondsToTicks(ns int64) timeUnit { return timeUnit(ns / 1000) }

func sleepTicks(d timeUnit) {
	for end := ticks() + d; ticks() < end; {
	}
}

func waitForEvents() {}
