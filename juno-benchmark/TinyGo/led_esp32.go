//go:build esp32

package main

import "machine"

// ledPin is the AI Thinker ESP32-CAM's red LED (GPIO33).
const ledPin = machine.GPIO33
