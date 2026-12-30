//go:build mps2_an505

package runtime

// The Cortex-M33 starts in the secure state, so the addresses are the secure aliases.
const (
	mps2FPGAIO    = 0x50302000
	mps2Frequency = 20_000_000
)
