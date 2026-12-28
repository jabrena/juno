---
title: "Speaker"
description: "Speaker: tones and 16-bit samples on the M5Stack Cardputer, Chain Captain and CoreP4X through MCU.getAudio()."
layout: page
---

`MCU.getAudio()` returns the built-in speaker of the M5Stack Cardputer, Chain Captain and CoreP4X; the compiler
rejects it on every other board. Take it once at startup and reuse it. `setVolume` takes 0 (mute) to 255, `tone(frequencyHz,
durationMillis)` plays a tone and `stop()` ends it early:

```java
Audio audio = MCU.getAudio();
audio.setVolume(96);
audio.tone(440, 180);
```

`play(samples, sampleCount, sampleRate)` plays mono 16-bit PCM from a caller-owned `short[]`, replacing any sound in
progress. The speaker reads the buffer while it plays, so leave it unchanged until `isPlaying()` returns `false`.

[`ChainCaptainButtonsSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainButtonsSpeaker.java)
plays a different tone for each button, and
[`ChainCaptainVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainVoiceRecorder.java)
plays back what the [Microphone](../microphone) recorded. On the Chain Captain the speaker and the microphone share one
codec, so starting a tone or a sample stops the microphone. Unit tests pass a `mock(Audio.class)`.
