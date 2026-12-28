---
title: "Microphone"
description: "Microphone: the microphones of the M5Stack Chain Captain and CoreP4X through MCU.getMicrophones(), recording into caller-owned buffers."
layout: page
---

`MCU.getMicrophones()` returns an array with the board's microphones. Index 0 is the only microphone, or the left one on
a board with two; index 1 is then the right one. The M5Stack Chain Captain has one and the CoreP4X two; the compiler
rejects the call on every other board. On a `Microphone`,
`begin()` starts it, and `record(samples, sampleCount, sampleRate)` queues a mono 16-bit capture into a caller-owned
`short[]`. The capture runs in the background: keep the buffer until `isRecording()` returns `false`, or call
`end()` to stop early, which keeps the samples already written. Allocate the buffer once, at startup:

```java
private static final int SAMPLE_RATE = 8000;
private static final short[] RECORDING = new short[3 * SAMPLE_RATE];

Microphone microphone = MCU.getMicrophones()[0];
if (microphone.begin() && microphone.record(RECORDING, RECORDING.length, SAMPLE_RATE)) {
    while (microphone.isRecording()) {
        Delay.millis(10);
    }
}
```

On the Chain Captain, the microphone and the [Speaker](../speaker) share one codec: starting a capture stops the speaker, and a tone or a
sample stops the microphone.
[`ChainCaptainVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainVoiceRecorder.java)
records up to three seconds with button A, draws the wave on the display while it captures, and plays it back on the
speaker. [`CoreP4xVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xVoiceRecorder.java)
records both of the CoreP4X's microphones at the same time. Unit tests pass a `mock(Microphone.class)`.
