---
title: "Mould King 4.0 hub"
description: "Remote-controlling Mould King 4.0 hubs and their motors from Java over Bluetooth LE advertising."
layout: page
---

Juno can control the Mould King 4.0 hub (`M0006`) from a board with Bluetooth LE advertising. The hub is a receiver:
the board broadcasts control telegrams and the hub does not establish a BLE connection or send telemetry back. It
therefore does not appear as a connectable device in a normal BLE scan.

<img src="../../images/bt/mould-king-hub-40.png" alt="Mould King 4.0 Bluetooth hub" width="280">

## Protocol model

The hub has three channels, selected on the hub itself, and four output ports (`A` to `D`) per channel. A connection
telegram puts a powered-on hub into Bluetooth control mode. Command telegrams then set the speed of every port on all
three channels. The protocol has seven speed steps in each direction and a stop value; it has no separate brake or
feedback state.

| API type | Purpose |
|---|---|
| [`RemoteMouldKing40`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/remote/mouldking/RemoteMouldKing40.java) | Sends connection, speed, stop and disconnect broadcasts. |
| [`MKMotor`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/remote/mouldking/MKMotor.java) | Exposes one hub port as a `DCMotor`. |
| `MKChannel` and `MKPort` | Select one of three channels and ports `A` through `D`. |

Create the remote and motors once at startup. `RemoteMouldKing40` keeps caller-owned buffers and broadcasts the current
state without allocating in the control loop. Use a fixed application id so a hub that already follows this board
continues to do so after a restart.

## Chain Captain example

[`ChainCaptainMouldKing`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/mouldking/ChainCaptainMouldKing.java)
connects to channel 1 and shows its four outputs on the M5Stack Chain Captain. PREV selects the previous motor, OK
decreases its speed and NEXT increases it.

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.remote.mouldking.ChainCaptainMouldKing \
  -Djuno.board=m5stack-chain-captain -Djuno.port=<PORT>
```

The hub must be powered on before the connection telegram is sent. Because the protocol has no acknowledgement or
telemetry, `isMoving()` and `getSpeed()` describe the last command sent by the board, not a measured motor state.
