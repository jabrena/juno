//go:build mps2

package machine

// QEMU models no GPIO block on the MPS2 machines, so a pin is a level kept in memory, as in the emulated Arduino platform's
// gpio.cpp: a toggle costs the call and the store.

import (
	"runtime/volatile"
	"unsafe"
)

const deviceName = "MPS2"

const (
	PinInput PinMode = iota
	PinOutput
)

var (
	pinModes  [256]volatile.Register8
	pinLevels [256]volatile.Register8
)

func (p Pin) Configure(config PinConfig) { pinModes[p].Set(uint8(config.Mode)) }

func (p Pin) Set(high bool) {
	if high {
		pinLevels[p].Set(1)
	} else {
		pinLevels[p].Set(0)
	}
}

func (p Pin) Get() bool { return pinLevels[p].Get() != 0 }

// UART is the machine's CMSDK UART0, the console. The benchmark only writes.
type UART struct{}

var (
	UART0  = &UART{}
	Serial = UART0

	uartData    = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2UART + 0x00)))
	uartState   = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2UART + 0x04)))
	uartControl = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2UART + 0x08)))
	uartDivider = (*volatile.Register32)(unsafe.Pointer(uintptr(mps2UART + 0x10)))
)

// InitSerial starts the console; Reset_Handler (runtime_mps2.go) calls it through initStdio.
func InitSerial() {
	uartDivider.Set(16)
	uartControl.Set(1)
}

func (uart *UART) WriteByte(c byte) error {
	for uartState.Get()&1 != 0 {
	}
	uartData.Set(uint32(c))
	return nil
}

func (uart *UART) Buffered() int { return 0 }

func (uart *UART) ReadByte() (byte, error) { return 0, nil }
