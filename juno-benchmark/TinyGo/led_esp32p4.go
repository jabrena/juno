//go:build esp32p4

package main

import "machine"

// ledPin is GPIO39, free on the M5Stack CoreP4X's M5-Bus: the board has no LED on a GPIO.
const ledPin = machine.GPIO39
