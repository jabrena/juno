---
title: "Feature Inventory"
description: "The full, up-to-date inventory of what Juno supports and what's still missing."
layout: page
---

| Feature | What it covers |
|---|---|
| [Java subset](java-subset) | The language itself, grouped by topic: data types, the program's entry point, object-oriented programming, control flow, arrays, lambdas, exceptions, concurrency and the JDK classes Juno supports. Start here to learn what Java code runs on the board. |
| [Memory model](memory-model) | How a program uses the microcontroller's memory: flash and RAM, startup, the stack, the fixed 8 KiB arena and its garbage collector, the `juno.*` memory flags, and how many threads and arrays each board can hold. |
| [JLS 17 conformance](jls-17-conformance) | How Juno maps each section of the Java Language Specification's Memory Model (chapter 17) to a focused example and to the boards it runs on. |
| [Board features](board-features) | What each board supports beyond the language: Wi-Fi, HTTP and email, Bluetooth, USB, displays, storage and shields, compared board by board in one table. |
| [Security](security) | How Juno stores credentials, validates HTTPS certificates, synchronises time with SNTP and verifies the TLS protocol supported by each board runtime. |
| [Maven plugin](juno-maven-plugin) | The Maven goals that compile, verify, flash and monitor a program: `juno:compile`, `juno:verify`, `juno:flash` and `juno:monitor`. |
