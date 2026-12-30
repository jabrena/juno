#!/usr/bin/env bash
# Runs the loop and GPIO benchmark in Docker, per language on each board it supports, and prints one table per board.
#
# Usage, from the repository root (after ./mvnw install -DskipTests for the Juno languages: juno:compile resolves the
# plugin from ~/.m2):
#   juno-benchmark/run-benchmarks.sh [--boards "<id> ..."] <language>...
#   juno-benchmark/run-benchmarks.sh --report
#
# Languages: juno-asm juno-llvm cpp-arduino c-idf rust tinygo micropython espruino nanoframework.
# Boards (docker/boards.sh): the ESP32 boards (Nano ESP32, Cardputer, T-Display-S3, Chain Captain, ESP32-CAM) and the
# RISC-V CoreP4X boot on Espressif's QEMU; the UNO R3 runs on simavr, cycle by cycle; the Cortex-M boards (UNO R4 WiFi, UNO Q, Portenta H7, Pico 2 W)
# run on the QEMU machine with their CPU, on a clock that counts instructions. Each language runs on every board it supports unless --boards narrows the list:
#   juno-asm, juno-llvm, cpp-arduino            all eleven
#   tinygo                                      all but the Portenta H7, which TinyGo has no target for
#   c-idf                                       the ESP32 boards and the CoreP4X
#   rust                                        the ESP32 boards
#   micropython                                 all but the UNO R3 and the UNO R4 WiFi, which it has no port for
#   espruino, nanoframework                     none: their firmware does not run the program on any of them under
#                                               QEMU (see the README); --boards still runs them, to retry a new build
#
# Toolchains: juno-llvm needs JUNO_LLVM_HOME (Espressif's esp-clang) for the ESP32 boards and the CoreP4X, and JUNO_AVR_LLVM_HOME
# (upstream LLVM with its AVR and ARM targets) for the UNO R3 and the Cortex-M boards. Images: the ESP32 Arduino builds use JUNO_XTENSA_IMAGE (the juno-xtensa image maven.yaml
# publishes), the Cortex-M ones JUNO_QEMU_IMAGE (its juno-qemu image), the rest BENCHMARK_IMAGE_TEMPLATE, a printf template with one %s for the docker/Dockerfile target; unset
# or not pullable, each image is built locally. QEMU runs on the host CPU: compare its rows with each other, not with a
# real board. simavr counts the UNO R3's own cycles, so its times are the board's. The Cortex-M clock advances 16 ns per
# instruction, the CoreP4X's 8 ns: their times count instructions, whatever the host or the board's speed.
#
# Logs go to juno-benchmark/target/results/<board>/<language>.log and the tables to target/results/RESULTS.md; --report
# only rebuilds the tables from the logs already there (the workflow runs each language in its own job, then reports).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
benchmark="$root/juno-benchmark"
results="$benchmark/target/results"
main_class=io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark
juno_version="$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$benchmark/Juno/pom.xml" | head -1)"
limit_compiled="${BENCHMARK_QEMU_LIMIT:-1800}"
limit_interpreted="${BENCHMARK_INTERPRETER_LIMIT:-3600}"
# shellcheck source=docker/boards.sh
. "$benchmark/docker/boards.sh"

boards_override=""
report_only=0
languages=()
while [ "$#" -gt 0 ]; do
    case "$1" in
        --boards) boards_override="$2"; shift 2 ;;
        --report) report_only=1; shift ;;
        *) languages+=("$1"); shift ;;
    esac
done

supported_boards() {
    case "$1" in
        juno-asm | juno-llvm | cpp-arduino) echo "$BOARDS" ;;
        tinygo) echo "$ESP32_BOARDS $RISCV_BOARDS arduino-uno-r3 arduino-uno-r4-wifi arduino-uno-q raspberry-pi-pico-2-w" ;;
        c-idf) echo "$ESP32_BOARDS $RISCV_BOARDS" ;;
        rust) echo "$ESP32_BOARDS" ;;
        espruino | nanoframework) echo "" ;;
        micropython) echo "$ESP32_BOARDS $RISCV_BOARDS arduino-uno-q arduino-portenta-h7 raspberry-pi-pico-2-w" ;;
        *) return 1 ;;
    esac
}

# The juno-xtensa image: the published one, else built locally with every ESP32 core.
xtensa_image() {
    if [ -n "${JUNO_XTENSA_IMAGE:-}" ] && docker pull -q "$JUNO_XTENSA_IMAGE" >&2; then
        echo "$JUNO_XTENSA_IMAGE"
        return
    fi
    docker build -q -t juno-benchmark/xtensa "$root/juno-compiler/src/test/docker/xtensa" >&2
    echo juno-benchmark/xtensa
}

# The juno-qemu image, with the Cortex-M boards' emulated Arduino platform: the published one, else built locally.
qemu_image() {
    if [ -n "${JUNO_QEMU_IMAGE:-}" ] && docker pull -q "$JUNO_QEMU_IMAGE" >&2; then
        echo "$JUNO_QEMU_IMAGE"
        return
    fi
    docker build -q -t juno-benchmark/qemu "$root/juno-compiler/src/test/docker/qemu" >&2
    echo juno-benchmark/qemu
}

# A docker/Dockerfile target's image: the published one, else built locally.
benchmark_image() {
    local published
    if [ -n "${BENCHMARK_IMAGE_TEMPLATE:-}" ]; then
        # shellcheck disable=SC2059
        published="$(printf "$BENCHMARK_IMAGE_TEMPLATE" "$1")"
        if docker pull -q "$published" >&2; then
            echo "$published"
            return
        fi
    fi
    docker build -q --target "$1" -t "juno-benchmark/$1" "$benchmark/docker" >&2
    echo "juno-benchmark/$1"
}

# The image an Arduino sketch builds and runs in for a board: the AVR core and simavr, the emulated Cortex-M platform and
# QEMU, or the ESP32 cores and Espressif's QEMU.
arduino_image() {
    board_settings "$1"
    case "$CHIP" in
        avr) benchmark_image avr ;;
        arm) qemu_image ;;
        *) xtensa_image ;;
    esac
}

# Runs an image with the runner scripts at /benchmark and the given source folder at the given mount point.
run_in() {
    local image="$1" source="$2" mount="$3"
    shift 3
    docker run --rm -v "$benchmark/docker:/benchmark:ro" -v "$source:$mount:ro" "$image" "$@"
}

run_juno() {
    local board="$1" sketch name main="$main_class"
    local arena=()
    shift
    board_settings "$board"
    # A 24 KiB arena on the ESP32 boards, as the Xtensa conformance runs use; the other boards keep their default.
    case "$CHIP" in esp32*) arena=(-Djuno.Xmx=24k) ;; esac
    # The CoreP4X has no built-in LED: its entry point toggles a free pin.
    [ "$board" != m5stack-core-p4x ] || main=io.github.jabrena.juno.benchmark.CoreP4xLoopAndGpioBenchmark
    rm -rf "$benchmark/Juno/target/juno"
    "$root/mvnw" -q -f "$benchmark/Juno/pom.xml" compile juno:compile -Djuno.main="$main" \
        -Djuno.board="$board" ${arena[@]+"${arena[@]}"} "$@"
    sketch="$(dirname "$(find "$benchmark/Juno/target/juno" -maxdepth 2 -name '*LoopAndGpioBenchmark*.ino' | head -1)")"
    name="$(basename "$sketch")"
    # The sketch keeps its folder name: arduino-cli wants the .ino named after its folder.
    run_in "$(arduino_image "$board")" "$sketch" "/sketch/$name" \
        /benchmark/run-arduino.sh "$board" "/sketch/$name" "$limit_compiled"
}

run_juno_asm() {
    run_juno "$1"
}

run_juno_llvm() {
    local home
    board_settings "$1"
    # Espressif's clang has no AVR or ARM target; the upstream LLVM release has both.
    case "$CHIP" in
        avr | arm) home="${JUNO_AVR_LLVM_HOME:-}" ;;
        *) home="${JUNO_LLVM_HOME:-}" ;;
    esac
    if [ -z "$home" ]; then
        echo "run-benchmarks.sh: juno-llvm on $1 needs JUNO_LLVM_HOME (esp-clang) or JUNO_AVR_LLVM_HOME (upstream LLVM: AVR, ARM)" >&2
        return 1
    fi
    run_juno "$1" -Djuno.backend=llvm -Djuno.llvm.home="$home"
}

run_cpp_arduino() {
    run_in "$(arduino_image "$1")" "$benchmark/CPP-Arduino" /src \
        /benchmark/run-arduino.sh "$1" /src/LoopAndGpioBenchmark "$limit_compiled"
}

run_c_idf() {
    run_in "$(benchmark_image c-idf)" "$benchmark/C-IDF" /src /benchmark/run-c-idf.sh "$1" "$limit_compiled"
}

run_rust() {
    run_in "$(benchmark_image rust)" "$benchmark/Rust" /src /benchmark/run-rust.sh "$1" "$limit_compiled"
}

run_tinygo() {
    run_in "$(benchmark_image tinygo)" "$benchmark/TinyGo" /src /benchmark/run-tinygo.sh "$1" "$limit_compiled"
}

run_micropython() {
    run_in "$(benchmark_image micropython)" "$benchmark/MicroPython" /src \
        python3 /benchmark/run-repl.py micropython "$1" "$limit_interpreted"
}

run_espruino() {
    run_in "$(benchmark_image espruino)" "$benchmark/Espruino" /src \
        python3 /benchmark/run-repl.py espruino "$1" "$limit_interpreted"
}

run_nanoframework() {
    run_in "$(benchmark_image nanoframework)" "$benchmark/NanoFramework" /src \
        /benchmark/run-nanoframework.sh "$1" "$limit_interpreted"
}

failed=0
mkdir -p "$results"
if [ "$report_only" -eq 0 ]; then
    # The ${...+...} form keeps an empty list working under set -u in macOS's bash 3.2.
    for language in ${languages[@]+"${languages[@]}"}; do
        function="run_${language//-/_}"
        if ! declare -F "$function" >/dev/null || ! supported_boards "$language" >/dev/null; then
            echo "run-benchmarks.sh: unknown language '$language'" >&2
            exit 2
        fi
        for board in ${boards_override:-$(supported_boards "$language")}; do
            mkdir -p "$results/$board"
            # On GitHub Actions each board's output folds into its own section of the job log.
            if [ -n "${GITHUB_ACTIONS:-}" ]; then
                echo "::group::$language on $board"
            else
                echo "=== $language on $board ===" >&2
            fi
            # One board's failure is recorded and the next board still runs.
            if "$function" "$board" 2>&1 | tee "$results/$board/$language.log"; then
                outcome=passed
            else
                outcome=failed
                failed=1
            fi
            [ -z "${GITHUB_ACTIONS:-}" ] || echo "::endgroup::"
            if [ "$outcome" = failed ]; then
                message="$language on $board failed; see $results/$board/$language.log"
                if [ -n "${GITHUB_ACTIONS:-}" ]; then
                    echo "::error title=$language on $board::$message"
                else
                    echo "run-benchmarks.sh: $message" >&2
                fi
            fi
        done
    done
fi

# The value of the last "<name> <count> <value>ms" line of a log, wherever it sits on the line (simavr prefixes UART
# output), or "-" when the run never printed it.
milliseconds() {
    local value
    value="$(grep -aoE "$2 [0-9]+ [0-9]+ms" "$1" 2>/dev/null | tail -1 | awk '{ print $3 }' || true)"
    if [ -z "$value" ]; then echo "-"; else echo "${value%ms} ms"; fi
}

frequency() {
    local hz
    if grep -aq "gpio-toggle unsupported" "$1" 2>/dev/null; then
        echo "n/a (no GPIO)"
        return
    fi
    hz="$(grep -aoE "gpio-frequency [0-9]+Hz" "$1" 2>/dev/null | tail -1 | awk '{ print $2 }' || true)"
    [ -z "$hz" ] && { echo "-"; return; }
    awk -v hz="${hz%Hz}" 'BEGIN {
        if (hz >= 1000000) printf "%.1f MHz\n", hz / 1000000;
        else if (hz >= 1000) printf "%.0f KHz\n", hz / 1000;
        else printf "%d Hz\n", hz }'
}

row() {
    local log="$1" language="$2" platform="$3"
    [ -f "$log" ] || return 0
    printf '| %s | %s | %s | %s | %s |\n' "$language" "$platform" "$(milliseconds "$log" for-loop)" \
        "$(milliseconds "$log" while-loop)" "$(frequency "$log")"
}

board_table() {
    local directory="$results/$1"
    [ -d "$directory" ] || return 0
    echo
    echo "### $2"
    echo
    echo "| Language | Platform | for loop (10M) | while loop (10M) | GPIO toggle frequency |"
    echo "|---|---|---|---|---|"
    # run-c-idf.sh builds the CoreP4X with a later release.
    local idf="IDF v5.5.0"
    [ "$1" != m5stack-core-p4x ] || idf="IDF v5.5.4"
    row "$directory/c-idf.log" C "$idf"
    row "$directory/cpp-arduino.log" "C++" "Arduino core"
    row "$directory/rust.log" Rust "esp-hal 1.2.3"
    row "$directory/tinygo.log" Go "TinyGo 0.45.0"
    row "$directory/juno-asm.log" Java "Juno $juno_version, ASM backend"
    row "$directory/juno-llvm.log" Java "Juno $juno_version, LLVM backend"
    row "$directory/micropython.log" MicroPython "MicroPython v1.29.0"
    row "$directory/espruino.log" JavaScript "Espruino 2v29 (no Bluetooth)"
    row "$directory/nanoframework.log" "C#" "nanoFramework 1.18 (ESP32 firmware)"
}

board_name() {
    case "$1" in
        arduino-nano-esp32) echo "Nano ESP32" ;;
        m5stack-cardputer) echo "Cardputer" ;;
        lilygo-t-display-s3) echo "T-Display-S3" ;;
        m5stack-chain-captain) echo "Chain Captain" ;;
        ai-thinker-esp32-cam) echo "ESP32-CAM" ;;
        m5stack-core-p4x) echo "CoreP4X" ;;
        arduino-uno-r3) echo "UNO R3" ;;
        arduino-uno-r4-wifi) echo "UNO R4 WiFi" ;;
        arduino-uno-q) echo "UNO Q" ;;
        arduino-portenta-h7) echo "Portenta H7" ;;
        raspberry-pi-pico-2-w) echo "Pico 2 W" ;;
        *) echo "$1" ;;
    esac
}

# One row per language, one column per Juno board: whether that pair ran and printed a complete round.
coverage_table() {
    local language board cell header="| Language |" rule="|---|"
    for board in $BOARDS; do
        header="$header $(board_name "$board") |"
        rule="$rule:-:|"
    done
    echo
    echo "### Coverage"
    echo
    echo "$header"
    echo "$rule"
    for language in juno-asm juno-llvm cpp-arduino c-idf rust tinygo micropython espruino nanoframework; do
        printf '| %s |' "$language"
        for board in $BOARDS; do
            log="$results/$board/$language.log"
            if ! printf ' %s ' $(supported_boards "$language") | grep -q " $board "; then
                cell="n/a"
            elif [ ! -f "$log" ]; then
                cell="not run"
            elif grep -aqE "gpio-frequency [0-9]+Hz|gpio-toggle unsupported" "$log"; then
                cell="✅"
            else
                cell="❌"
            fi
            printf ' %s |' "$cell"
        done
        echo
    done
    echo
    echo "✅ complete round · ❌ ran without a complete round (see the language's job log) ·"
    echo "n/a: the language does not run on that board under emulation."
    echo
    echo "Espruino is n/a on every board: its prebuilt ESP32 firmware crashes in Bluetooth under QEMU, and a 2v29"
    echo "build without Bluetooth and Wi-Fi still asserts after the banner on the ESP32-S3 boards and runs out of"
    echo "memory before the REPL on the ESP32-CAM, so the benchmark script never runs."
    echo
    echo "Rust is paused in the workflow (not run): its esp-hal program prints nothing after boot on the ESP32-S3"
    echo "boards under QEMU, while it runs on the ESP32-CAM; run-benchmarks.sh rust runs it locally."
    echo
    echo "nanoFramework is n/a on every board: its prebuilt ESP32 firmware starts Wi-Fi at boot and faults on the Wi-Fi"
    echo "MAC registers (0x60033c00) QEMU does not model on the ESP32-CAM, and its ESP32-S3 firmware prints nothing on"
    echo "UART0 after the bootloader, so the C# program never reports."
}

{
    echo "## Benchmark Results"
    coverage_table
    board_table arduino-nano-esp32 "Arduino Nano ESP32 (ESP32-S3, QEMU)"
    board_table m5stack-cardputer "M5Stack Cardputer (ESP32-S3, QEMU)"
    board_table lilygo-t-display-s3 "LILYGO T-Display-S3 (ESP32-S3, QEMU)"
    board_table m5stack-chain-captain "M5Stack Chain Captain (ESP32-S3, QEMU)"
    board_table ai-thinker-esp32-cam "AI Thinker ESP32-CAM (ESP32, QEMU)"
    board_table m5stack-core-p4x "M5Stack CoreP4X (ESP32-P4, QEMU: instruction counts)"
    board_table arduino-uno-r3 "Arduino UNO R3 (ATmega328P at 16 MHz, simavr: board timings)"
    board_table arduino-uno-r4-wifi "Arduino UNO R4 WiFi (Cortex-M4, QEMU: instruction counts)"
    board_table arduino-uno-q "Arduino UNO Q (Cortex-M33, QEMU: instruction counts)"
    board_table arduino-portenta-h7 "Arduino Portenta H7 (Cortex-M7, QEMU: instruction counts)"
    board_table raspberry-pi-pico-2-w "Raspberry Pi Pico 2 W (Cortex-M33, QEMU: instruction counts)"
    echo
    echo "QEMU runs the ESP32 boards on the CI host's CPU: compare those rows with each other, not with a real board."
    echo "simavr counts the UNO R3's own cycles, so its rows are the board's timings."
    echo "The UNO R4 WiFi, UNO Q, Portenta H7 and Pico 2 W run on QEMU machines that share only their CPU, with a clock"
    echo "that advances 16 ns per instruction and pins kept in memory: compare the rows of one board as instruction"
    echo "counts, never as the board's speed or its GPIO frequency. The CoreP4X's clock counts instructions too, 8 ns each."
} | tee "$results/RESULTS.md"

exit "$failed"
