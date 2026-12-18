---
title: "What was the motivation to create Juno?"
description: "Why Juno exists: the motivation behind compiling Java straight to Arduino, ESP32 and Raspberry Pi Pico boards."
date: 2026-09-12
layout: post
link: /blog/2026-09-12-juno-motivation/
blogVisible: true
---

Maybe it is not the first time that I try to create this kind of developments using Microcontrollers for Java but after [announcement from LEGO to discountue Lego Mindstorms](https://news.slashdot.org/story/22/10/28/1529211/lego-to-discontinue-mindstorms-robot-line-after-a-24-year-run) after 24 years in 2022, it was a good moment make a pause after now.

My first contributions to Java with smalls boards was with the contributions to [LeJOS Tutorial for NXT](https://lejos.sourceforge.io/nxt/nxj/tutorial/index.htm) and the redesign of [LeJOS Website](https://lejos.sourceforge.io/) in early 2000`s. In this age, develop with Java was not easy and the the whole project used [Apache Ant](https://ant.apache.org/) to build the project. In this period I learn so much about Java Design from great people like: [Lawrie Griffiths](https://github.com/lawrie), [Roger Glassey](https://ieor.berkeley.edu/people/roger-glassey/), [Andy Shaw](https://github.com/gloomyandy) & [Aswin Bouwmeester](https://nxttime.wordpress.com/). 

That period was very prolific many people contributed to [LeJOS](https://sourceforge.net/p/lejos/_members/) but in that moment, I collaborated adding new features but I didn´t have enought maturity to understand the beauty of Java Interfaces which model the solutions from LeJOS.

In the next generation, Lego Mindstorms EV3, Andy Shaw was able to build a nice runtime based on [Busybox](https://busybox.net/) with Java 8 support but the lack of Linux Package manager, USB support and other factors described here: https://www.juanantonio.info/blog/2017/03/20/why-use-ev3dev-lang-java.html triggred me to create [EV3Dev-lang-java](https://ev3dev-lang-java.github.io/#/). But suddently in 2022, discontinued EV3.

I was waiting for my plane to return to Madrid after talk in [JCconf 2026](https://jcconf.tw/2026/) and meanwhile I was taking a Coffee, JUno appeared in my mind? **What if I invent a way to run Java in Arduino boards?**
