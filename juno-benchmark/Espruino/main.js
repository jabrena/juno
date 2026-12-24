// Espruino (JavaScript) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and
// output format. Send it to the board with the Espruino Web IDE or the espruino CLI:
//
//   npx espruino -p <port> -b 115200 juno-benchmark/Espruino/main.js
//
// Espruino interprets the source, so the loops run as written. LED_PIN is D2, the LED of a classic ESP32 DevKit, as in
// FlintVN's reference, unless BENCHMARK_LED_PIN is defined first (the Docker runner sets the emulated board's LED).
var ITERATIONS = 10000000;
var TOGGLE_PASSES = 250000;
var TOGGLES_PER_PASS = 4;
var TOGGLE_CYCLES = TOGGLE_PASSES * TOGGLES_PER_PASS;
var LED_PIN = typeof BENCHMARK_LED_PIN !== "undefined" ? Pin(BENCHMARK_LED_PIN) : D2;
var sink = 0;
var counter = 0;
var round = 0;

function forLoop() {
  for (var i = 0; i < ITERATIONS; i++) {
    sink = i;
  }
}

function whileLoop() {
  counter = 0;
  while (counter < ITERATIONS) {
    counter++;
  }
}

function toggle() {
  for (var pass = 0; pass < TOGGLE_PASSES; pass++) {
    digitalWrite(LED_PIN, 1);
    digitalWrite(LED_PIN, 0);
    digitalWrite(LED_PIN, 1);
    digitalWrite(LED_PIN, 0);
    digitalWrite(LED_PIN, 1);
    digitalWrite(LED_PIN, 0);
    digitalWrite(LED_PIN, 1);
    digitalWrite(LED_PIN, 0);
  }
}

function report(name, count, value, unit) {
  console.log(name + " " + count + " " + Math.round(value) + unit);
}

function benchmarkRound() {
  round++;
  console.log("Espruino loop and GPIO benchmark round " + round);

  var start = getTime();
  forLoop();
  report("for-loop", ITERATIONS, (getTime() - start) * 1000, "ms");

  start = getTime();
  whileLoop();
  report("while-loop", ITERATIONS, (getTime() - start) * 1000, "ms");

  start = getTime();
  toggle();
  var elapsed = Math.max((getTime() - start) * 1000000, 1);
  report("gpio-toggle", TOGGLE_CYCLES, elapsed, "us");
  console.log("gpio-frequency " + Math.round(TOGGLE_CYCLES * 1000000 / elapsed) + "Hz");
  setTimeout(benchmarkRound, 5000);
}

pinMode(LED_PIN, "output");
setTimeout(benchmarkRound, 5000);
