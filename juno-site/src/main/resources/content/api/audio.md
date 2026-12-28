---
title: "Audio"
description: "Audio: the M5Stack speakers through MCU.getAudio() and microphones through MCU.getMicrophones()."
layout: page
---

Speaker plays tones and 16-bit samples on the M5Stack Cardputer, Chain Captain and CoreP4X. Microphone
records the Chain Captain's microphone, or the CoreP4X's two, into caller-owned buffers. Neither allocates a Java object once it is taken at startup.

| API | What it provides | Complete example |
|---|---|---|
| [Speaker](speaker) | `MCU.getAudio()`: `tone`, `setVolume`, `stop`, and `play` for mono 16-bit PCM. | [`ChainCaptainButtonsSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainButtonsSpeaker.java) |
| [Microphone](microphone) | `MCU.getMicrophones()`: the board's microphones as an array, each with mono 16-bit capture into a caller-owned buffer. | [`ChainCaptainVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainVoiceRecorder.java) |
