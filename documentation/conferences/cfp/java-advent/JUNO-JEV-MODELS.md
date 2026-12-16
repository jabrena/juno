# Running JEV Models on Microcontrollers with Juno

When we think about Java and Artificial Intelligence, we usually imagine applications running on servers, cloud infrastructure or powerful computers. When we think about microcontrollers, however, languages such as C, C++ are often the first choices.

But what happens when we bring these two worlds together?

Can we run an AI model directly on a microcontroller using Java, without a Java Virtual Machine, without a connection to a remote AI service and with only a few hundred kilobytes of memory?

In this article, we will explore how to integrate these types of models into Java applications, compile them into native firmware and execute them directly on Microcontrollers.

Our objective is not to generate intelligence in the cloud, but to bring decision-making closer to the physical world if possible.

## Types of AI models

In recent years, Artificial Intelligence has become strongly associated with Large Language Models (LLMs). However, language models represent only one part of a much broader ecosystem of AI models.

Different problems require different capabilities. Lets review in the above table different kind of models to be used in the context of Microcontrollers:

| Model type | What it produces | Example on a Microcontroller |
|---|---|---|
| Language model | Text | Answer a short question about the device |
| Decision model | The next action to take | Decide which actuator to activate |
| Vision model | Recognized objects in an image | Detect whether a person is in front of a camera |
| Anomaly detection model | A flag for unexpected behavior | Detect abnormal vibration in a motor |
| Regression model | A numerical estimate | Estimate energy consumption |

## What is a JEV Model?

Jev is an AI model from [TypeSafe AI](https://typesafe.ai/), released in 2026, and the first of a new kind of model that TypeSafe calls System One models. Its name comes from the economist [William Stanley Jevons](https://en.wikipedia.org/wiki/William_Stanley_Jevons). A System One model is built for fast, intuitive decisions rather than slow, step-by-step reasoning.

Unlike a language model, Jev does not generate free-form text. It receives a description of the current state together with one or more typed questions, such as a true/false question, a choice between options or a score on an ordered scale. For each question it returns a probability distribution over answers that were defined in advance. TypeSafe summarizes this as "unstructured state in, typed probabilistic decisions out": the result is a structured value that software can use directly, not text that a person has to read.

## Introduction to JEV capabilities in Juno

Juno applies the same idea, a state in and a decision out, at the scale of a microcontroller. It offers everything needed to go from a trained model to a decision made on the board:

- **A compact model format.** A JEV1 file stores a linear decision model with its weights quantized to 8-bit integers, so a model takes from a few hundred bytes to a few tens of kilobytes, and its size is known before it is built.
- **A model builder on the build machine.** The `juno-dm` module trains, quantizes, encodes and runs JEV models in plain Java, computing exactly what the board computes, so a model can be tested on the computer before it is deployed.
- **A Java API on the board.** `MCU.getDecisionModel()` returns a `DecisionModel`. Its `evaluate(state, legalActions)` method takes the current features and the allowed actions and returns the chosen action, without allocating memory.
- **Two ways to deploy a model.** The build links the JEV1 file named by `-Djuno.dm.model` into the firmware, so one upload carries the program and its model together. On boards with PSRAM, `begin(card, path)` can instead load a model from an SD card, so the model can change without reflashing.

### Training JEV Models in Java to solve concrete problems

A JEV model is a table of weights: one row per action and one column per feature. Training means finding the weights that make the best action get the highest score in each state the application can be in.

Before writing any code, every JEV model needs answers to four design questions.

| Question | What to decide | Why it matters |
|---|---|---|
| What are the actions? | The fixed list of things the application can do, numbered from 0, and how it knows which of them are legal in a given state. | The application passes only the legal actions to `evaluate`, so the model chooses among valid options and never has to learn which actions are forbidden. |
| What is the state? | The features: the numbers that describe the current situation to the model. | The model only sees these numbers, and each action's score is a weighted sum of them. If a good decision depends on combinations of values that a weighted sum cannot express, the model cannot learn it, however long it is trained. |
| Where do the right answers come from? | The source of the best action, or of a score for each action, in example states: an exact solver, a simulation, recorded expert decisions or measured outcomes. | The model can only be as good as the answers it learns from. |
| How do we turn the answers into weights? | The method that fits the weights and biases to those answers, from computing them directly to training them iteratively over many examples. | The method decides how close the model gets to the right answers and how much data and time training needs. |

### Modeling a JEV Model to play Tic Tac Toe

Tic-Tac-Toe is a good first exercise because the game is small enough to know the perfect move in every position, so we can build a model that never plays a wrong move and check that claim exhaustively. These are the answers to the four questions:

| Question | Answer for Tic-Tac-Toe |
|---|---|
| What are the actions? | Nine actions, one per cell (0 to 8, row by row). The legal actions are the empty cells. |
| What is the state? | One feature per position: the 4,520 reachable positions where the game is not over yet. The state has a 1 for the current position and 0 everywhere else (a one-hot encoding). Nine features, one per cell, would make it hard for a linear model to play perfectly, because a good move depends on combinations of cells. With one-hot positions, the score of an action is simply its weight in that position. |
| Where do the right answers come from? | Tic-Tac-Toe is solved, so no examples from human games are needed. A minimax search plays every game to the end and scores each move 1 for a win, 0 for a draw and -1 for a loss, for the player who moves. |
| How do we turn the answers into weights? | Because the state is one-hot, no iterative training is needed: the weight for an action in a position is the minimax score of that move, and the biases are zero. The highest-scoring legal action is then always one of the best moves. |

In the Juno repository, the `TicTacToeModelArtifact` class puts these decisions together to produce `TIC_TAC_TOE.JEV`, the model the Tic-Tac-Toe examples link into the firmware. It collects every reachable position (`TicTacToeDataset`), scores every legal move with the minimax oracle (`TicTacToeOracle`), turns those scores into weights and quantizes them to 8-bit integers (`TicTacToeModelFactory`), and writes the JEV1 file with `JevModelCodec` from `juno-dm`. Its `main` method takes the output file as its first argument; with `index` as a second argument, it writes instead the table that maps each board to its feature number, which the board-side examples use to build the one-hot state:

```java
package io.github.jabrena.juno.usecases.ai.dm;

import io.github.jabrena.juno.dm.JevModelCodec;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.StringJoiner;

/** The reproducible binary artifact for the exhaustive tic-tac-toe JEV model. */
public final class TicTacToeModelArtifact {
    private TicTacToeModelArtifact() {
    }

    /** Encodes the quantized model produced by the exhaustive dataset and minimax oracle. */
    public static byte[] encoded() {
        TicTacToeDataset dataset = TicTacToeDataset.exhaustive();
        TicTacToeModelFactory factory = new TicTacToeModelFactory(new TicTacToeOracle());
        return new JevModelCodec().write(factory.quantizedModel(dataset));
    }

    /** Encodes the model feature lookup as board-mask/index pairs for flash-resident examples. */
    public static String indexTable() {
        TicTacToeDataset dataset = TicTacToeDataset.exhaustive();
        StringJoiner table = new StringJoiner("");
        for (int index = 0; index < dataset.size(); index++) {
            TicTacToePosition position = dataset.positions().get(index);
            table.add(String.format(Locale.ROOT, "%04x%04x", (position.xMask() << 9) | position.oMask(), index));
        }
        return table.toString();
    }

    /** Writes the reproducible artifact used by the compiler module. */
    public static void main(String[] arguments) throws IOException {
        if (arguments.length > 1 && arguments[1].equals("index")) {
            Files.writeString(Path.of(arguments[0]), indexTable());
        } else {
            Files.write(Path.of(arguments[0]), encoded());
        }
    }
}
```

Because `juno-dm` runs the quantized model exactly as the board does, a unit test checks the model on the computer before it is deployed: for each of the 4,520 positions, the move the model chooses must be as good as the best move minimax finds.

#### Calculating the size of a JEV model in advance

The size of a JEV1 file depends only on two numbers chosen in the design: the number of actions and the number of features. The file has a 9-byte header (the `JEV1` magic, a version byte and the two dimensions), then one row per action with a 4-byte scale, a 4-byte bias and one byte per feature:

```
size = 9 + actions × (8 + features)
```

So the size of a model is known before any training starts, and we can check it against the flash or PSRAM of the target board while we are still answering the design questions.

For Tic-Tac-Toe, `TIC_TAC_TOE.JEV` is 9 + 9 × (8 + 4,520) = 40,761 bytes. That is the price of a perfect player with a linear model, since every position needs its own column.

#### Playing Tic Tac Toe with a JEV Model

The `TicTacToeWebGame` example turns the model into a game you can play in a browser. The board joins Wi-Fi with the credentials stored in its Secret Store, serves a small web page and plays `X` against you, choosing every move with `TIC_TAC_TOE.JEV`. It runs on a board like **Arduino Nano ESP32**.

![Arduino Nano ESP32 board](arduino-nano-esp32.png)

Clone the project and install its modules, so the examples can use the Juno Maven plugin:

```bash
git clone https://github.com/jabrena/juno.git
cd juno
./mvnw install
```

Connect the board over USB and list the detected boards to find its serial port, such as `/dev/cu.usbmodem1101` on macOS or `COM3` on Windows:

```bash
./mvnw -f juno-examples/pom.xml juno:boards
```

Then compile the example, link the model into the firmware with `-Djuno.dm.model` and upload both in one step, replacing `<port>` with the port from the list:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.tictactoe.TicTacToeWebGame \
  -Djuno.board=arduino-nano-esp32 -Djuno.port=<port> \
  -Djuno.dm.model=src/main/resources/ai/dm/TIC_TAC_TOE.JEV
```

Once the upload finishes, the board connects to Wi-Fi and prints its address on the serial port every ten seconds. Open the serial monitor with the same port to read it:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-nano-esp32 -Djuno.port=<port>
```

The output looks like this, with the address your network gave the board:

```bash
JEV web game starting
JEV web game connecting
WiFi connected
JEV tic-tac-toe web game: http://192.168.1.50/
```

Open that address in a browser on the same network: the model has already played its opening move, and you play `O`. Press `Ctrl+C` to close the monitor; the game keeps running on the board.

The image below shows a finished game in the browser. The blue `O`s are the player's moves and the red `X`s are the moves the model chose on the Nano ESP32. The game ended in a draw, which is the best result either side can force with perfect play: a model that never makes a wrong move cannot be beaten, only tied. The **New game** button starts another game.

![Juno JEV Tic-Tac-Toe web game showing a drawn board](https://jabrena.github.io/juno/images/ia/tic-tac-toe.png)

### Modeling a JEV Model to play Connect four

Connect Four is played on a board of 7 columns and 6 rows: players drop discs into a column, and the first to line up four discs in a row, column or diagonal wins. The rules are almost as simple as Tic-Tac-Toe, but the game is far larger, and that changes how the model is built.

The Tic-Tac-Toe model works because it can afford to cover every possibility. The game has only 4,520 positions to decide in, so the model gives each one its own feature, and minimax can compute the perfect move for all of them in a moment. The model is really a table of perfect answers.

Connect Four has about 4.5 trillion positions. The same one-hot approach would need one feature per position, a model file of many terabytes, while the boards have megabytes of flash at most. Even before storing it, nobody could compute the perfect move for every position in a training run. So the strategy is the opposite one: instead of remembering every position, the model describes each move with a few features that mean the same thing in any position, such as "this move wins" or "after this move the opponent can win", and it learns from a sample of positions how much each feature is worth. A model built this way can decide in positions it has never seen, but it no longer plays perfectly.

| | Tic-Tac-Toe | Connect Four |
|---|---|---|
| Positions to decide in | 4,520 | About 4.5 trillion |
| State | One feature per position (one-hot) | 8 features per column that describe the move |
| Right answers | Exact minimax for every position | A depth-limited search for a sample of positions |
| Weights | Computed directly from the answers | Learned by training |
| Model size | 40,761 bytes | 457 bytes |
| Quality | Never plays a wrong move | Plays well, but can be beaten |

These are the answers to the four questions:

| Question | Answer for Connect Four |
|---|---|
| What are the actions? | Seven actions, one per column (0 to 6). The legal actions are the columns that are not full. |
| What is the state? | 56 features: a block of 8 for each column, describing what dropping a disc there would do for the player to move. A full column's block is all zero. |
| Where do the right answers come from? | `ConnectFourOracle`, a search that looks six moves ahead (negamax with alpha-beta pruning) and scores the positions where it stops by the lines each player can still complete. It labels each position with its preferred column. It does not solve the game, which would need a far deeper search than a training run can afford for every position. The positions come from 400 seeded games that follow the oracle, but play a random column a quarter of the time, so the model also sees the positions an imperfect opponent creates. |
| How do we turn the answers into weights? | `SharedWeightJevTrainer` from `juno-dm`, an averaged perceptron, learns the weights over 20 passes through the examples. All the columns share one set of 8 weights, because a winning or blocking move means the same in every column. The result is still an ordinary JEV model: each action's row holds the shared weights on its own block and zeros elsewhere. |

The eight features of each column's block are:

| Feature | Meaning |
|---|---|
| `WIN` | The move wins. |
| `BLOCK` | The opponent would win on that cell. |
| `LOSES` | After the move, the opponent can win at once. |
| `SPOIL` | The move makes the player's own winning cell above it playable, so the opponent can block it. |
| `THREES` | The lines through the cell that the move leaves with three own discs and one empty cell. |
| `TWOS` | The lines through the cell that the move leaves with two own discs and two empty cells. |
| `DENIED` | The lines through the cell that held two or more opponent discs and none of the player's. |
| `CENTRE` | 3 minus the column's distance from the centre column. |

In the Juno repository, the `ConnectFourModelArtifact` class puts these decisions together to produce `CONNECT_FOUR.JEV`. It generates the labelled positions (`ConnectFourDataset` with `ConnectFourOracle`), encodes each one as features (`ConnectFourFeatures`), trains and quantizes the model (`ConnectFourModelFactory` with `SharedWeightJevTrainer`), and writes the JEV1 file with `JevModelCodec`. A fixed seed makes the training deterministic, so the same code always produces the same file. Its `main` method takes the output file as its only argument:

```java
package io.github.jabrena.juno.usecases.ai.dm;

import io.github.jabrena.juno.dm.JevModelCodec;
import io.github.jabrena.juno.dm.SharedWeightJevTrainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The reproducible JEV1 artifact for the trained Connect Four model, {@code juno-examples/src/main/resources/ai/dm/CONNECT_FOUR.JEV}. */
public final class ConnectFourModelArtifact {
    /** The oracle's search depth for the training labels. */
    public static final int ORACLE_DEPTH = 6;
    static final long SEED = 1L;
    static final int GAMES = 400;
    static final double EXPLORATION = 0.25;
    static final int EPOCHS = 20;

    private ConnectFourModelArtifact() {
    }

    /** The training dataset: seeded games labelled by the depth-{@value #ORACLE_DEPTH} oracle. */
    public static ConnectFourDataset dataset() {
        return ConnectFourDataset.generate(new ConnectFourOracle(ORACLE_DEPTH), SEED, GAMES, EXPLORATION);
    }

    /** Trains, quantizes and encodes the model from {@link #dataset()}. */
    public static byte[] encoded() {
        var factory = new ConnectFourModelFactory(
                new ConnectFourFeatures(),
                new SharedWeightJevTrainer(ConnectFourPosition.COLUMNS, ConnectFourFeatures.PER_COLUMN, EPOCHS));
        return new JevModelCodec().write(factory.quantizedModel(dataset()));
    }

    /** Writes the artifact to the path in {@code arguments[0]}. */
    public static void main(String[] arguments) throws IOException {
        Files.write(Path.of(arguments[0]), encoded());
    }
}
```

Because the model no longer plays perfectly, the unit tests check how well it plays on positions from 100 other seeded games that it was not trained on. The model agrees with the oracle on about 61% of those positions, always takes an immediate win when one exists, never lets the opponent win at once when another move avoids it, and wins at least 98 of 100 games against a random player with either colour.

#### Calculating the size of the Connect Four model

With 7 actions and 56 features, the same formula gives `CONNECT_FOUR.JEV` a size of 9 + 7 × (8 + 56) = 457 bytes, about 90 times smaller than the Tic-Tac-Toe model for a much larger game. The size depends on how many features describe a move, not on how many positions the game has, which is what makes this approach scale.

#### Playing Connect Four with a JEV Model

The `ConnectFourWebGame` example serves Connect Four in a browser in the same way. You play yellow and the model plays red. On the board, the `ConnectFourGame` class computes the same 56 features the model was trained on, from buffers allocated once at startup. It runs on a board like **Arduino Nano ESP32**.

With the project cloned and installed and the port found with `juno:boards`, as for Tic-Tac-Toe, compile the example, link the model and upload both in one step:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.connectfour.ConnectFourWebGame \
  -Djuno.board=arduino-nano-esp32 -Djuno.port=<port> \
  -Djuno.dm.model=src/main/resources/ai/dm/CONNECT_FOUR.JEV
```

Then open the serial monitor to read the board's address:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-nano-esp32 -Djuno.port=<port>
```

Before joining Wi-Fi, the board prints the model's dimensions and asks it for two known moves, a block and a win, to show that it reads the board correctly:

```bash
JEV Connect Four starting
model: 7 actions, 56 features
self-test block: column 0
self-test win: column 3
JEV Connect Four connecting
WiFi connected
JEV Connect Four web game: http://192.168.1.50/
```

Open that address in a browser on the same network. The image below shows a game the model won: the red discs are the model's moves, and the circled disc is its last one, completing four in a row. The two buttons start a new game with either you or the model moving first.

![Juno JEV Connect Four web game showing the model winning](https://jabrena.github.io/juno/images/ia/connect-four.png)

### Helping Doom Slayer to survive Doom 1 Episode 1

DOOM was released in December 1993, so this December it turns 33. To celebrate, the last example plays its shareware episode, *Knee-Deep in the Dead* (maps E1M1 to E1M9), with a game engine written in Java and compiled with Juno. On a board like the **LILYGO T-Display-S3**, nobody holds the controls: the CPU plays the whole episode, and a JEV model decides how the marine behaves in every frame.

![Doom running on a LilyGO board, with a tablet dashboard showing the tactic chosen by the JEV1 model](doom.png)

Doom is different from the two board games in two ways. First, the model does not control everything. Walking the route to the exit, aiming and choosing a weapon stay in the game engine, written as ordinary Java code. The model only picks the *tactic* for the current frame, such as walking on, standing still, or fighting a monster by closing in, backing away or strafing. Second, there is no oracle. A game of Doom cannot be solved like Tic-Tac-Toe or searched a few moves ahead like Connect Four: monsters move, shots miss and the result of a decision only shows many frames later. So the right answers come from two other sources: a set of hand-written rules that the model first imitates, and then the outcome of playing the real maps, which the model is improved against.

| | Tic-Tac-Toe | Connect Four | Doom |
|---|---|---|---|
| What the model decides | The whole move | The whole move | The tactic; the engine moves, aims and shoots |
| State | One feature per position (one-hot) | 8 features per column that describe the move | One feature per situation (one-hot) |
| Right answers | Exact minimax for every position | A depth-limited search for a sample of positions | Hand-written rules, then the outcome of playing the maps |
| Weights | Computed directly from the answers | Learned by training | Learned by imitation, then improved by search |
| Model size | 40,761 bytes | 457 bytes | 849 bytes |

These are the answers to the four questions:

| Question | Answer for Doom |
|---|---|
| What are the actions? | Five tactics: `ADVANCE` (walk the route to the exit, stepping off it for pickups), `HOLD` (stand and look around, catching its breath after a kill), `CLOSE_IN` (shoot while walking up to the monster, as the fist and the chainsaw need), `RETREAT` (shoot while backing away) and `SHOOT` (shoot while strafing from side to side). Only `ADVANCE` and `HOLD` are legal unless a monster is engaged, so the model can never start a fight with nothing to fight. |
| What is the state? | 160 features, one for each situation the marine can be in (a one-hot encoding, as for Tic-Tac-Toe). A situation combines five values: the phase (nothing in sight, catching its breath after a kill, reacting to a new monster, engaged, or on the final run to the exit), the engaged monster's range (too close, near, in sight, or no monster), whether the marine is badly hurt, whether it fights with the fist or the chainsaw, and whether its view is roughly on the monster. 5 × 4 × 2 × 2 × 2 = 160. The `Tactics` class computes this index, and the same code builds the training examples on the computer and the state the board evaluates, so the two can never drift apart. |
| Where do the right answers come from? | First, from scripted rules, a hand-written pilot: hold after a kill, close in with the fist or the chainsaw while healthy, retreat when hurt or when the monster comes too close, otherwise shoot while strafing, and walk on in every other case. Then, from outcomes: playing the nine maps of the shareware episode in the real engine and scoring each run. Reaching the exit is worth most, more with health to spare and in fewer frames; short of it, a run is worth how far along the route the marine got, how long it lived and how many monsters it killed. |
| How do we turn the answers into weights? | `DoomJevTraining` works in two steps. **Imitation:** it plays every map, labels every frame with the tactic the rules pick, and counts, for each feature, how often each tactic was picked; the weight of a tactic is its share. It repeats this three times, letting the model trained so far play the later rounds, so the model also learns the situations its own choices lead to. **Improvement:** it treats the model as a table of one tactic per situation and runs a search for 120 steps. Each step tries another tactic in one situation the episode visits, plays every map with four different seeds, and keeps the change only if the episode goes better. A small bias on `ADVANCE` makes the marine walk on when a situation has no evidence. |

#### Calculating the size of the Doom model

With 5 actions and 160 features, the formula gives `DOOM.JEV` a size of 9 + 5 × (8 + 160) = 849 bytes. A model smaller than a kilobyte decides the tactics of a whole episode, because the engine does the hard work of moving and aiming, and the model only has to choose between five tactics in 160 situations.

## Takeaways

- **Not every AI problem needs a language model.** When an application has to choose between a fixed set of actions, a decision model returns a choice that the code can use directly, with no text to parse.
- **Four questions come before any code.** What the actions are, what the state is, where the right answers come from and how to turn them into weights. Most of the work in the three examples went into answering them, not into training.
- **The features decide what a model can learn.** A linear model only adds up weighted features. Tic-Tac-Toe plays perfectly because each position has its own feature, while Connect Four plays well with only 8 features per column because they describe what a move does in any position.
- **The source of the right answers sets the limit of the model.** Exact minimax gives a perfect player, a depth-limited search gives a good one, and when no oracle exists, as in Doom, hand-written rules and the results of playing the game take its place.
- **Give the model a narrow decision.** In Doom, the engine moves, aims and shoots, and the model only picks one of five tactics. That is why 849 bytes are enough to play a whole episode.
- **The size is known before training.** With `9 + actions × (8 + features)`, you can check a model against the flash or PSRAM of the board while you are still designing it: 40,761, 457 and 849 bytes for the three examples.
- **Train and test on the computer, run on the board.** `juno-dm` computes exactly what the board computes, so the unit tests check the deployed model in plain Java, and on the board `DecisionModel.evaluate` decides without allocating memory.
- **Java runs all of it.** The training, the tests, the game logic and the firmware are all written in Java, and run without a JVM or a cloud service on boards with a few hundred kilobytes of memory.

## Sources

- https://typesafe.ai/blog/introducing-system-one-models-and-jev 
- https://aws.amazon.com/es/blogs/machine-learning/use-decision-models-with-amazon-bedrock-agentcore-evaluations/ 
- https://github.com/jabrena/juno
- https://jabrena.github.io/juno/
