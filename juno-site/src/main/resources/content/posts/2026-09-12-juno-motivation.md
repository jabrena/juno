---
title: "What was the motivation to create JUno?"
description: "Why JUno exists: the motivation behind compiling Java straight to Arduino, ESP32 and Raspberry Pi Pico boards."
date: 2026-09-12
layout: post
link: /blog/2026-09-12-juno-motivation/
blogVisible: true
---

After my talk at [JCConf 2026](https://jcconf.tw/2026/), I was having a coffee at the hotel, killing time before heading to the airport for my flight back to Madrid, when the idea behind JUno popped into my head:

> What if I invented something to run Java on Arduino boards?

In the past, I had seen similar initiatives like [haiku-vm](https://haiku-vm.sourceforge.net/), but they were discontinued. My initial premise was to build something that runs modern Java versions like Java 27 and uses standard Maven plugins, so that any user could flash Java programs onto microcontrollers in an easy way.

## The LeJOS spirit lives on

It is not the first time that I have tried to create or contribute to this kind of project, running Java on microcontrollers, but after [LEGO announced it was discontinuing LEGO Mindstorms](https://news.slashdot.org/story/22/10/28/1529211/lego-to-discontinue-mindstorms-robot-line-after-a-24-year-run) in 2022, that chapter came to an end.

For more than 20 years, a group of Java enthusiasts developed and maintained [LeJOS](https://lejos.sourceforge.io/) in a healthy way. During that period I learned so much about Java design from great people like [Lawrie Griffiths](https://github.com/lawrie), [Roger Glassey](https://ieor.berkeley.edu/people/roger-glassey/), [Andy Shaw](https://github.com/gloomyandy) and [Aswin Bouwmeester](https://nxttime.wordpress.com/). It was a very prolific period, and [many people contributed to LeJOS](https://sourceforge.net/p/lejos/_members/). It is amazing how the original idea from **Jose Solorzano**, [TinyVM](https://tinyvm.sourceforge.net/), evolved into LeJOS.

## What has changed in the last 10 years?

Microcontrollers in general have evolved enormously. Today you can find great products from manufacturers like `Arduino`, `M5Stack`, `LILYGO`, `STM` and `Raspberry Pi`, and their boards include features that in the past were only found on computer boards running Linux, such as:

- Multi-core CPUs to run tasks in parallel
- USB host support to handle 2D lidars or cameras
- Over-the-air (OTA) updates, like on smartphones
- Secure elements and TrustZone to store secrets
- Enough memory and CPU power to run small AI models

Boards like these are no longer toys, and I think they deserve a modern language.

## Why Java on a microcontroller?

Millions of developers write Java every day, but when they want to blink an LED or drive a robot, they have to switch to C++ and leave their tools behind. With JUno, you keep everything you already know:

- Your IDE, with code completion, refactoring and debugging
- Maven to build, and a plugin to compile, flash and monitor the board
- JUnit and mocks, so you can test your program on your laptop before you flash it
- Modern language features like records, sealed classes, pattern matching, lambdas and virtual threads

## A different approach: compile, don't interpret

TinyVM, LeJOS and haiku-vm all put a virtual machine on the device that interprets the bytecode. That works, but the interpreter costs time on every instruction and takes memory that the program could use. The alternative is to compile the bytecode instead of interpreting it, and the Java world already has good examples. [GraalVM Native Image](https://www.graalvm.org/latest/reference-manual/native-image/) compiles a whole application ahead of time into a standalone executable that starts instantly and needs much less memory than a JVM. [TornadoVM](https://www.tornadovm.org/) compiles Java bytecode for hardware the JVM was never designed for, like GPUs and FPGAs. Neither of them targets microcontrollers, though.

JUno follows that path: it reads the `.class` files that `javac` produces and compiles them ahead of time into native code for each board (Thumb-2 for ARM, Xtensa for ESP32 and AVR for the UNO R3), with an experimental LLVM backend as an alternative. Like GraalVM, it analyzes the whole program at build time, but for boards with kilobytes of RAM instead of servers with gigabytes. There is no VM on the board, only your program and a small runtime. Your code runs at native speed, and almost all the RAM is available for your data.

## What's next

There is still a long way to go: more boards, more of the JDK, and a faster code generator. If you are a Java developer who has always wanted to play with hardware, follow the [Getting Started](../../getting-started) guide, grab a board and flash your first program. The code is on [GitHub](https://github.com/jabrena/juno), and issues, ideas and pull requests are very welcome.

***Thanks to everyone in the LeJOS community for the inspiration. The spirit lives on.***

Juan Antonio
