// C++ (Arduino core) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and
// output format, on the arduino:esp32 core that Juno's Nano ESP32 programs build on, so the difference between this
// row and the Juno rows is Juno's own code. The volatile globals keep gcc from removing the loops, exactly as the
// volatile fields do in the Java version. Build and upload with arduino-cli:
//
//   arduino-cli compile --fqbn arduino:esp32:nano_nora juno-benchmark/CPP-Arduino/LoopAndGpioBenchmark
//   arduino-cli upload  --fqbn arduino:esp32:nano_nora -p <port> juno-benchmark/CPP-Arduino/LoopAndGpioBenchmark

#if !defined(LED_BUILTIN) && defined(CONFIG_IDF_TARGET_ESP32P4)
// The M5Stack CoreP4X has no LED on a GPIO: G39 is free on its M5-Bus, as in Juno.
#define LED_BUILTIN 39
#endif

#ifndef LED_BUILTIN
// The AI Thinker ESP32-CAM's variant defines no LED_BUILTIN: its red LED is GPIO33, as in Juno. Neither does the
// emulated Cortex-M platform, whose pins are only memory.
#define LED_BUILTIN 33
#endif

static const int32_t ITERATIONS = 10000000;
static const int32_t TOGGLE_PASSES = 250000;
static const int32_t TOGGLES_PER_PASS = 4;
static const int32_t TOGGLE_CYCLES = TOGGLE_PASSES * TOGGLES_PER_PASS;

static volatile int32_t sink;
static volatile int32_t counter;
static uint32_t roundNumber = 0;

static void forLoop() {
  for (int32_t i = 0; i < ITERATIONS; i++) {
    sink = i;
  }
}

static void whileLoop() {
  counter = 0;
  while (counter < ITERATIONS) {
    counter++;
  }
}

static void toggle() {
  for (int32_t pass = 0; pass < TOGGLE_PASSES; pass++) {
    digitalWrite(LED_BUILTIN, HIGH);
    digitalWrite(LED_BUILTIN, LOW);
    digitalWrite(LED_BUILTIN, HIGH);
    digitalWrite(LED_BUILTIN, LOW);
    digitalWrite(LED_BUILTIN, HIGH);
    digitalWrite(LED_BUILTIN, LOW);
    digitalWrite(LED_BUILTIN, HIGH);
    digitalWrite(LED_BUILTIN, LOW);
  }
}

static void report(const char* name, int32_t count, uint32_t time, const char* unit) {
  Serial.print(name);
  Serial.print(' ');
  Serial.print(count);
  Serial.print(' ');
  Serial.print(time);
  Serial.println(unit);
}

void setup() {
  Serial.begin(115200);
  pinMode(LED_BUILTIN, OUTPUT);
}

void loop() {
  delay(5000);
  roundNumber++;
  Serial.print("C++ loop and GPIO benchmark round ");
  Serial.println(roundNumber);

  uint32_t start = millis();
  forLoop();
  report("for-loop", ITERATIONS, millis() - start, "ms");

  start = millis();
  whileLoop();
  report("while-loop", ITERATIONS, millis() - start, "ms");

  start = micros();
  toggle();
  uint32_t elapsed = micros() - start;
  report("gpio-toggle", TOGGLE_CYCLES, elapsed, "us");
  Serial.print("gpio-frequency ");
  Serial.print((uint32_t) ((uint64_t) TOGGLE_CYCLES * 1000000ULL / (elapsed > 0 ? elapsed : 1)));
  Serial.println("Hz");
}
