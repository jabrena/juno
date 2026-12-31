---
title: "JDM1 decision models"
description: "Use JDM1 decision models from Java programs running on a Juno board."
layout: page
---

`DecisionModel` evaluates a fixed set of legal actions against a caller-owned state and returns the highest-scoring
action. Load a model once with `MCU.getDecisionModel().begin()`, then call `evaluate(state, legalActions)` whenever the
application needs a decision.

## What is a JDM1 model?

JDM1 means **Juno Decision Model, version 1**. It is a compact, quantized decision model for problems where the program supplies a
fixed-length feature vector and a list of currently legal actions. Each action has one row of weights and a bias; the
model computes a score for every legal action and returns the highest-scoring one. An illegal action is never scored.

```text
score(action) = bias[action] + Σ weight[action][feature] × state[feature]
```

JDM1 is not a general neural-network runtime: it has no layers, activation functions or sampling. The quality of the
decision comes from the features and weights produced on the build machine. The board evaluator reads caller-owned
`int[]` buffers and allocates nothing during `evaluate`.

## JDM1 files

The build-time `juno-dm` module trains or constructs a model and writes one deterministic `JDM1` file. Its header stores
the version, action count and feature count, followed by one float scale, one float bias and one signed-byte weight per
feature for each action. The weight is `byte × scale`, so the file size is predictable:

```text
9 + actions × (8 + features) bytes
```

The compiler validates the header and file length, embeds a linked model in flash, and rejects a missing or malformed
model before the board is flashed. The tracked models currently include `TIC_TAC_TOE.JDM1` and `CONNECT_FOUR.JDM1` in
`juno-examples/src/main/resources/ai/dm/`.

JDM1 was called JEV1 in Juno 0.2.0 and earlier. Only the name and the first four bytes of the file changed, from `JEV1`
to `JDM1`; a file with the old header is rejected, so rebuild it with the current `juno-dm`.

## Modeling a problem

A JDM1 model is a table of weights: one row per action, one column per feature. Training finds the weights that give
the best action the highest score in each state. Before writing any code, answer four design questions:

| Question | What to decide | Why it matters |
|---|---|---|
| What are the actions? | A fixed list of what the application can do, numbered from zero, and how the program knows which are legal in a given state. | Only legal actions are passed to `evaluate`, so the model never has to learn to avoid forbidden ones. |
| What is the state? | The numeric features that describe the situation. | The model sees only these numbers and a score is a weighted sum of them, so a good decision that depends on a combination a weighted sum cannot express cannot be learned. |
| Where do the right answers come from? | The best action, or a score per action, for example states: an exact solver, a simulation, recorded expert decisions or measured outcomes. | The model can only be as good as these answers. |
| How do we turn the answers into weights? | The method that fits the weights and biases, from direct computation to iterative training. | It decides how close the model gets to the answers and how much data and training time it needs. |

The datasets, oracles and model factories for the tracked models live in the `usecases.ai.dm` test package of
`juno-examples` and are built with `juno-dm`.

## Current board support

| Board | Model storage |
|---|---|
| [M5Stack Chain Captain](../../../boards/esp32/m5stack-chain-captain) | Flash for linked models; SD-card loading into PSRAM |
| [LILYGO T-Display-S3](../../../boards/esp32/lilygo-t-display-s3) | Flash for linked models; SD-card loading into PSRAM |
| [Nano ESP32](../../../boards/arduino/arduino-nano-esp32) | Flash for linked models; SD-card loading into PSRAM |
| [AI Thinker ESP32-CAM](../../../boards/esp32/ai-thinker-esp32-cam) | Flash for linked models; SD-card loading into PSRAM |
| [Portenta H7](../../../boards/arduino/arduino-portenta-h7) | Flash for linked models; SD-card loading into SDRAM |

JDM1 models do not require PSRAM or SDRAM when linked from flash. The optional `begin(card, path)` overload loads the
model into external memory, so it needs a board with PSRAM or SDRAM and an SD card.

## Connect Four example

[`ConnectFourWebGame`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/connectfour/ConnectFourWebGame.java)
serves a Connect Four game in the browser, and the linked `CONNECT_FOUR.JDM1` model chooses the board's moves. The
human plays yellow and the model plays red; two buttons start a new game with either side moving first.

The model answers the four questions this way:

- **Actions:** the 7 columns; a column is legal while it is not full.
- **State:** 56 features computed on the board by
  [`ConnectFourGame`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/connectfour/ConnectFourGame.java)
  from buffers it allocates once at startup.
- **Right answers:** an oracle, a depth-limited negamax search with alpha-beta pruning, labels example positions.
- **Weights:** `juno-dm`'s shared-weight trainer, quantized and written by `ConnectFourModelArtifact`.

The resulting file is 457 bytes: 9 + 7 × (8 + 56). The model plays a reasonable game but does not solve Connect Four.

<img src="../../../images/ia/connect-four.png" alt="Juno JDM1 Connect Four web game showing the model winning" width="420">

### Launching it on a board

The game reads `wifi.ssid` and `wifi.password` from the board's secret store, so provision them once with
`juno:secret`. Then install the project, find the board's serial port, and flash the example with the model linked:

```bash
./mvnw install
./mvnw -f juno-examples/pom.xml juno:boards

./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.connectfour.ConnectFourWebGame \
  -Djuno.board=arduino-nano-esp32 -Djuno.port=<port> \
  -Djuno.dm.model=src/main/resources/ai/dm/CONNECT_FOUR.JDM1

./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-nano-esp32 -Djuno.port=<port>
```

The board loads the model, runs two self-test positions, joins Wi-Fi and prints its address:

```text
JDM1 Connect Four starting
model: 7 actions, 56 features
self-test block: column 0
self-test win: column 3
JDM1 Connect Four connecting
WiFi connected
JDM1 Connect Four web game: http://192.168.1.50/
```

Open that address in a browser on the same network to play. Any board from the table above works: change
`-Djuno.board` to its id.

## Other examples

The other tracked models are in `juno-examples/src/main/resources/ai/dm/`; each example links its model with
`-Djuno.dm.model`.

| Example | Model | What the model decides |
|---|---|---|
| [`TicTacToeWebGame`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/tictactoe/TicTacToeWebGame.java) | `TIC_TAC_TOE.JDM1` | The computer's move in a browser tic-tac-toe game. The model is trained on the answers of an exhaustive search of the game. |
| [`TicTacToeDecisionModel`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/tictactoe/TicTacToeDecisionModel.java) | `TIC_TAC_TOE.JDM1` | The opening move from an empty board, printed on Serial: the smallest program that loads and runs a model. |
| [`Runner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/runner/Runner.java) | `RUNNER.JDM1` | When the robot jumps in an endless runner, in MACHINE mode; in HUMAN mode the buttons do. |
| [`LogoFinder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/logofinder/LogoFinder.java) | `LOGO.JDM1` | "Logo or other?" for each of about 1,500 icons, to find the one hidden logo, split over the subtasks of a `StructuredTaskScope`. It is built with `-Djuno.Xmx=192k` and the LLVM backend. |

