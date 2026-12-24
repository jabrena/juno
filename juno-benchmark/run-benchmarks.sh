#!/usr/bin/env bash
# Runs the loop and GPIO benchmark in Docker, per language and board, and prints the results tables.
#
# Usage, from the repository root (after ./mvnw install -DskipTests for the Juno languages: juno:compile resolves the
# plugin from ~/.m2):
#   juno-benchmark/run-benchmarks.sh [--board <id>] <language>...
#   juno-benchmark/run-benchmarks.sh --report
#
# Languages: juno-asm juno-llvm cpp-arduino c-idf rust tinygo micropython espruino nanoframework.
# Boards: arduino-nano-esp32 (ESP32-S3, the default) and ai-thinker-esp32-cam (classic ESP32), the Juno boards
# Espressif's QEMU emulates, one per chip (docker/boards.sh). micropython and espruino run only on the ESP32-CAM: their
# ESP32-S3 firmware keeps the REPL on native USB, which QEMU does not model. nanoframework runs on nanoclr, the
# nanoFramework virtual device, on the host CPU and without GPIO, whatever the board.
#
# juno-llvm needs JUNO_LLVM_HOME, the home of Espressif's esp-clang. Images: the Juno and C++ languages use
# JUNO_XTENSA_IMAGE (the juno-xtensa image maven.yaml publishes), the others BENCHMARK_IMAGE_TEMPLATE, a printf
# template with one %s for the docker/Dockerfile target; unset or not pullable, each image is built locally.
# QEMU and nanoclr run on the host CPU: compare the rows with each other, not with a real board.
#
# Each run's log goes to juno-benchmark/target/results/<board>/<language>.log and the tables to
# juno-benchmark/target/results/RESULTS.md; --report only rebuilds the tables from the logs already there (the
# benchmark workflow runs each pair in its own job, then the report from their downloaded logs).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
benchmark="$root/juno-benchmark"
results="$benchmark/target/results"
main_class=io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark
juno_version="$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$benchmark/Juno/pom.xml" | head -1)"
limit_compiled="${BENCHMARK_QEMU_LIMIT:-1800}"
limit_interpreted="${BENCHMARK_INTERPRETER_LIMIT:-3600}"

board=arduino-nano-esp32
report_only=0
languages=()
while [ "$#" -gt 0 ]; do
    case "$1" in
        --board) board="$2"; shift 2 ;;
        --report) report_only=1; shift ;;
        *) languages+=("$1"); shift ;;
    esac
done

# The juno-xtensa image: the published one, else built locally (the ESP32-CAM needs the extra cores).
xtensa_image() {
    if [ -n "${JUNO_XTENSA_IMAGE:-}" ] && docker pull "$JUNO_XTENSA_IMAGE" >&2; then
        echo "$JUNO_XTENSA_IMAGE"
        return
    fi
    local extra_cores=false
    [ "$board" = arduino-nano-esp32 ] || extra_cores=true
    docker build --build-arg EXTRA_CORES="$extra_cores" -t "juno-benchmark/xtensa-$extra_cores" \
        "$root/juno-compiler/src/test/docker/xtensa" >&2
    echo "juno-benchmark/xtensa-$extra_cores"
}

# A docker/Dockerfile target's image: the published one, else built locally.
benchmark_image() {
    local published
    if [ -n "${BENCHMARK_IMAGE_TEMPLATE:-}" ]; then
        # shellcheck disable=SC2059
        published="$(printf "$BENCHMARK_IMAGE_TEMPLATE" "$1")"
        if docker pull "$published" >&2; then
            echo "$published"
            return
        fi
    fi
    docker build --target "$1" -t "juno-benchmark/$1" "$benchmark/docker" >&2
    echo "juno-benchmark/$1"
}

# Runs an image with the runner scripts at /benchmark and the given source folder at /src.
run_in() {
    local image="$1" source="$2"
    shift 2
    docker run --rm -v "$benchmark/docker:/benchmark:ro" -v "$source:/src:ro" "$image" "$@"
}

run_juno() {
    local image sketch
    image="$(xtensa_image)"
    rm -rf "$benchmark/Juno/target/juno"
    # A 24 KiB arena, as the Xtensa conformance runs use: the benchmark allocates nothing in its loops.
    "$root/mvnw" -q -f "$benchmark/Juno/pom.xml" compile juno:compile -Djuno.main="$main_class" \
        -Djuno.board="$board" -Djuno.Xmx=24k "$@"
    sketch="$(dirname "$(find "$benchmark/Juno/target/juno" -maxdepth 2 -name 'LoopAndGpioBenchmark*.ino' | head -1)")"
    docker run --rm -v "$benchmark/docker:/benchmark:ro" -v "$sketch:/sketch/$(basename "$sketch"):ro" "$image" \
        /benchmark/run-arduino.sh "$board" "/sketch/$(basename "$sketch")" "$limit_compiled"
}

run_juno_asm() {
    run_juno
}

run_juno_llvm() {
    if [ -z "${JUNO_LLVM_HOME:-}" ]; then
        echo "run-benchmarks.sh: juno-llvm needs JUNO_LLVM_HOME, the home of Espressif's esp-clang" >&2
        return 1
    fi
    run_juno -Djuno.backend=llvm -Djuno.llvm.home="$JUNO_LLVM_HOME"
}

run_cpp_arduino() {
    run_in "$(xtensa_image)" "$benchmark/CPP-Arduino" \
        /benchmark/run-arduino.sh "$board" /src/LoopAndGpioBenchmark "$limit_compiled"
}

run_c_idf() {
    run_in "$(benchmark_image c-idf)" "$benchmark/C-IDF" /benchmark/run-c-idf.sh "$board" "$limit_compiled"
}

run_rust() {
    run_in "$(benchmark_image rust)" "$benchmark/Rust" /benchmark/run-rust.sh "$board" "$limit_compiled"
}

run_tinygo() {
    run_in "$(benchmark_image tinygo)" "$benchmark/TinyGo" /benchmark/run-tinygo.sh "$board" "$limit_compiled"
}

run_micropython() {
    run_in "$(benchmark_image micropython)" "$benchmark/MicroPython" \
        python3 /benchmark/run-repl.py micropython "$board" "$limit_interpreted"
}

run_espruino() {
    run_in "$(benchmark_image espruino)" "$benchmark/Espruino" \
        python3 /benchmark/run-repl.py espruino "$board" "$limit_interpreted"
}

run_nanoframework() {
    run_in "$(benchmark_image nanoframework)" "$benchmark/NanoFramework" \
        /benchmark/run-nanoframework.sh "$limit_interpreted"
}

failed=0
mkdir -p "$results"
if [ "$report_only" -eq 0 ]; then
    # The ${...+...} form keeps an empty list working under set -u in macOS's bash 3.2.
    for language in ${languages[@]+"${languages[@]}"}; do
        function="run_${language//-/_}"
        if ! declare -F "$function" >/dev/null; then
            echo "run-benchmarks.sh: unknown language '$language'" >&2
            exit 2
        fi
        # nanoclr is the same virtual device whatever the board.
        log_board="$board"
        [ "$language" = nanoframework ] && log_board=nanoclr
        mkdir -p "$results/$log_board"
        echo "=== $language on $log_board ===" >&2
        if ! "$function" 2>&1 | tee "$results/$log_board/$language.log"; then
            echo "run-benchmarks.sh: $language on $log_board failed; see $results/$log_board/$language.log" >&2
            failed=1
        fi
    done
fi

# The value of the last "<name> <count> <value><unit>" line of a log, or "-" when the run never printed it.
milliseconds() {
    local line
    line="$(grep -a "^$2 " "$1" 2>/dev/null | tail -1 | tr -d '\r' || true)"
    if [ -z "$line" ]; then
        echo "-"
    else
        echo "$line" | awk '{ v = $NF; sub(/ms$/, "", v); print v " ms" }'
    fi
}

frequency() {
    local raw
    if grep -aq "gpio-toggle unsupported" "$1" 2>/dev/null; then
        echo "n/a (no GPIO)"
        return
    fi
    raw="$(grep -a "^gpio-frequency " "$1" 2>/dev/null | tail -1 | tr -d '\r' | awk '{ print $2 }' || true)"
    [ -z "$raw" ] && { echo "-"; return; }
    awk -v hz="${raw%Hz}" 'BEGIN {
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
    row "$directory/c-idf.log" C "IDF v5.5.0"
    row "$directory/cpp-arduino.log" "C++" "Arduino core"
    row "$directory/rust.log" Rust "esp-hal 1.3.0"
    row "$directory/tinygo.log" Go "TinyGo 0.45.0"
    row "$directory/juno-asm.log" Java "Juno $juno_version, ASM backend"
    row "$directory/juno-llvm.log" Java "Juno $juno_version, LLVM backend"
    row "$directory/micropython.log" MicroPython "MicroPython v1.26.0"
    row "$directory/espruino.log" JavaScript "Espruino 2v29"
    row "$directory/nanoframework.log" "C#" "NanoFramework"
}

{
    echo "## Benchmark Results"
    board_table arduino-nano-esp32 "Arduino Nano ESP32 (ESP32-S3, QEMU)"
    board_table ai-thinker-esp32-cam "AI Thinker ESP32-CAM (ESP32, QEMU)"
    board_table nanoclr "nanoFramework virtual device (nanoclr, host CPU)"
    echo
    echo "QEMU and nanoclr run on the CI host's CPU: compare the rows with each other, not with a real board."
} | tee "$results/RESULTS.md"

exit "$failed"
