//go:build mps2

package main

import "machine"

// ledPin is any pin: the emulated Cortex-M boards keep their pins in memory.
const ledPin = machine.Pin(13)
