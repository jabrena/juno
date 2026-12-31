---
title: "APIs"
description: "The hardware, network and AI APIs a Juno program can use."
layout: page
---

Juno's APIs fall into eleven categories. Each category page lists its APIs with what they provide and a complete example.

| Category | APIs | Capability |
|---|---|---|
| [AI](ai) | [JDM1 decision models](ai/jdm), [JLM language models](ai/lm) | Let the board make decisions on its own, such as the next move in a game, and answer questions in plain text, with no cloud service. |
| [Observability](observability) | [Serial](observability/serial), [Syslog](observability/syslog) | See what your program is doing: print messages over the USB cable, or send them over Wi-Fi when the board is out of reach. |
| [SD Card](sdcard) | [SD Card](sdcard) | Read and write files on a microSD card, such as settings, logs or data collected by the board. |
| [Secrets](secrets) | [SecretStore](secrets) | Keep passwords and API keys safe on the board, out of your code and off the SD card. |
| [Internet](internet) | [Wifi](internet/wifi), [Time](internet/time), [HTTP client](internet/httpclient), [HTTP server](internet/httpserver), [Email](internet/email) | Connect the board to Wi-Fi to know the time, call web APIs, serve its own web pages and send or read email. |
| [Utils](utils) | [MVC](utils/mvc), [QR codes](utils/qr-codes), [Images](utils/images) | Build apps with several screens, show QR codes a phone can scan, and draw ready-made pictures. |
| [Hardware](hardware) | [Gpio](hardware/gpio), [I2C](hardware/i2c), [UART](hardware/uart), [Delay](hardware/delay), [Clock](hardware/clock) | Turn LEDs and motors on and off, read buttons and sensors, talk to add-on modules, wait and measure time. |
| [Display](display) | [Display](display/display) | Draw text, shapes and colors on the board's screen or an add-on display, with the same code for all of them. |
| [Input](input) | [Buttons](input/buttons), [Keyboard](input/keyboard), [Touch](input/touch) | React to the user: the board's buttons, the Cardputer's keyboard and a touch screen. |
| [Audio](audio) | [Speaker](audio/speaker), [Microphone](audio/microphone) | Play sounds and melodies through a speaker, and record sound with a microphone. |
| [OTA](ota) | [OTA](ota) | Update the program over Wi-Fi without a cable; on ESP32 boards, the board goes back to the previous version if the new one fails. |
