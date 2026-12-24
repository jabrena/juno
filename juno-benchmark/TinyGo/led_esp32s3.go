//go:build esp32s3

package main

import "machine"

// ledPin is the Nano ESP32's built-in LED (D13, GPIO48).
const ledPin = machine.GPIO48
