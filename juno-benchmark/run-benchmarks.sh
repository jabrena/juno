#!/usr/bin/env bash
# Runs the loop and GPIO benchmark of every implementation in Docker and prints the results table.
#
# Usage, from the repository root, after ./mvnw install -DskipTests (juno:compile resolves the plugin from ~/.m2):
#   juno-benchmark/run-benchmarks.sh [juno-asm] [juno-llvm] [c-idf] [micropython] [nanoframework]
#   juno-benchmark/run-benchmarks.sh --report
#
# juno-asm uses Juno's default assembly backend, juno-llvm -Djuno.backend=llvm with Espressif's esp-clang, which
# JUNO_LLVM_HOME names. With no arguments it runs all of them; --report only rebuilds the table from the logs already in target/results (the
# benchmark workflow runs each implementation in its own job, then the report from their downloaded logs).
# Juno and C (ESP-IDF) boot on the same Espressif QEMU ESP32-S3 machine, MicroPython on its classic ESP32 machine (the
# S3 builds keep their REPL on native USB, which QEMU does not model); C# runs on nanoclr, the nanoFramework virtual device, which has no GPIO. QEMU translates Xtensa code on the
# host CPU, so the times compare the implementations with each other on one host, not with a real board.
# Each run's log goes to juno-benchmark/target/results/<implementation>.log and the table to
# juno-benchmark/target/results/RESULTS.md.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
benchmark="$root/juno-benchmark"
results="$benchmark/target/results"
main_class=io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark
juno_version="$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$benchmark/Juno/pom.xml" | head -1)"
limit_qemu="${BENCHMARK_QEMU_LIMIT:-1800}"
limit_micropython="${BENCHMARK_MICROPYTHON_LIMIT:-2700}"
limit_nanoframework="${BENCHMARK_NANOFRAMEWORK_LIMIT:-3600}"

report_only=0
if [ "${1:-}" = "--report" ]; then
    report_only=1
    set --
elif [ "$#" -eq 0 ]; then
    set -- juno-asm juno-llvm c-idf micropython nanoframework
fi
mkdir -p "$results"

# Generates the Nano ESP32 sketch with the given extra juno:compile options and runs it on QEMU.
run_juno() {
    docker build --build-arg EXTRA_CORES=false -t juno-benchmark/juno "$root/juno-compiler/src/test/docker/xtensa"
    rm -rf "$benchmark/Juno/target/juno"
    "$root/mvnw" -q -f "$benchmark/Juno/pom.xml" compile juno:compile -Djuno.main="$main_class" \
        -Djuno.board=arduino-nano-esp32 "$@"
    local sketch
    sketch="$(dirname "$(find "$benchmark/Juno/target/juno" -maxdepth 2 -name 'LoopAndGpioBenchmark*.ino' | head -1)")"
    docker run --rm -v "$sketch:/sketch/$(basename "$sketch"):ro" -v "$benchmark/docker:/benchmark:ro" \
        juno-benchmark/juno /benchmark/run-juno.sh "/sketch/$(basename "$sketch")" "$limit_qemu"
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

run_c_idf() {
    docker build --target c-idf -t juno-benchmark/c-idf "$benchmark/docker"
    docker run --rm -v "$benchmark/C-IDF:/src:ro" juno-benchmark/c-idf /harness/run-c-idf.sh "$limit_qemu"
}

run_micropython() {
    docker build --target micropython -t juno-benchmark/micropython "$benchmark/docker"
    docker run --rm -v "$benchmark/MicroPython:/src:ro" juno-benchmark/micropython \
        python3 /harness/run-micropython.py "$limit_micropython"
}

run_nanoframework() {
    docker build --target nanoframework -t juno-benchmark/nanoframework "$benchmark/docker"
    docker run --rm -v "$benchmark/NanoFramework:/src:ro" juno-benchmark/nanoframework \
        /harness/run-nanoframework.sh "$limit_nanoframework"
}

failed=0
for implementation in "$@"; do
    [ "$report_only" -eq 1 ] && break
    echo "=== $implementation ===" >&2
    function="run_${implementation//-/_}"
    if ! declare -F "$function" >/dev/null; then
        echo "run-benchmarks.sh: unknown implementation '$implementation'" >&2
        exit 2
    fi
    if ! "$function" 2>&1 | tee "$results/$implementation.log"; then
        echo "run-benchmarks.sh: $implementation failed; see $results/$implementation.log" >&2
        failed=1
    fi
done

# The value of "<name> <count> <value><unit>" in a log, or "-" when the run never printed it.
value() {
    local line
    line="$(grep -a "^$2 " "$results/$1.log" 2>/dev/null | tail -1 | tr -d '\r' || true)"
    if [ -z "$line" ]; then
        echo "-"
    else
        echo "$line" | awk '{ print $NF }'
    fi
}

milliseconds() {
    local raw
    raw="$(value "$1" "$2")"
    [ "$raw" = "-" ] && { echo "-"; return; }
    echo "${raw%ms} ms"
}

frequency() {
    local raw
    if grep -aq "gpio-toggle unsupported" "$results/$1.log" 2>/dev/null; then
        echo "n/a (no GPIO)"
        return
    fi
    raw="$(grep -a "^gpio-frequency " "$results/$1.log" 2>/dev/null | tail -1 | tr -d '\r' | awk '{ print $2 }' || true)"
    [ -z "$raw" ] && { echo "-"; return; }
    awk -v hz="${raw%Hz}" 'BEGIN {
        if (hz >= 1000000) printf "%.1f MHz\n", hz / 1000000;
        else if (hz >= 1000) printf "%.0f KHz\n", hz / 1000;
        else printf "%d Hz\n", hz }'
}

row() {
    local implementation="$1" language="$2" platform="$3"
    [ -f "$results/$implementation.log" ] || return 0
    printf '| %s | %s | %s | %s | %s |\n' "$language" "$platform" "$(milliseconds "$implementation" for-loop)" \
        "$(milliseconds "$implementation" while-loop)" "$(frequency "$implementation")"
}

{
    echo "## Benchmark Results"
    echo
    echo "| Language | Platform | for loop (10M) | while loop (10M) | GPIO toggle frequency |"
    echo "|---|---|---|---|---|"
    row c-idf C "IDF v5.5.0 (QEMU ESP32-S3)"
    row juno-asm Java "Juno $juno_version, ASM backend (QEMU ESP32-S3)"
    row juno-llvm Java "Juno $juno_version, LLVM backend (QEMU ESP32-S3)"
    row micropython MicroPython "MicroPython v1.26.0 (QEMU ESP32)"
    row nanoframework "C#" "NanoFramework (nanoclr virtual device)"
    echo
    echo "QEMU and nanoclr run on the CI host's CPU: compare the rows with each other, not with a real board."
} | tee "$results/RESULTS.md"

exit "$failed"
