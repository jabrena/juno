#!/usr/bin/env bash
# Compile the UNO R3 Group 1 examples with both Juno backends and compare the Arduino reports.
# usage: compare-llvm-avr-group1.sh <llvm home> <arduino-cli image> <report directory> [parallel jobs]
set -euo pipefail

llvm_home="$1"
arduino_cli_image="$2"
reports="$3"
jobs="${4:-2}"
mkdir -p "$reports/sketches"

examples=(
  "io.github.jabrena.juno.language.Arrays"
  "io.github.jabrena.juno.language.BigNumberValues"
  "io.github.jabrena.juno.language.ControlFlow"
  "io.github.jabrena.juno.language.HelloWorld"
  "io.github.jabrena.juno.language.Inheritance"
  "io.github.jabrena.juno.language.Interfaces"
  "io.github.jabrena.juno.language.MathFunctionsSinglePrecision"
  "io.github.jabrena.juno.language.Methods"
  "io.github.jabrena.juno.language.Objects"
  "io.github.jabrena.juno.language.PrimitiveTypes"
  "io.github.jabrena.juno.language.RandomNumbers"
  "io.github.jabrena.juno.language.Strings"
  "io.github.jabrena.juno.language.UuidValues"
  "io.github.jabrena.juno.language.Variables"
  "io.github.jabrena.juno.language.WeakUuid"
  "io.github.jabrena.juno.api.GcDemo"
  "io.github.jabrena.juno.api.hardware.gpio.Blink"
  "io.github.jabrena.juno.api.hardware.gpio.SosBeacon"
  "io.github.jabrena.juno.api.hardware.i2c.I2cScanner"
  "io.github.jabrena.juno.api.hardware.security.SecretStoreCheck"
)

printf '%s\n' "${examples[@]}" > "$reports/examples.txt"

# Generates one example with one backend, compiles it with arduino-cli and records its flash and SRAM use.
# Every step checks its own status: compile_one calls this from an if, where bash ignores set -e.
compile_backend() {
  local main="$1" backend="$2" name out log sketch docker_log flash ram
  local backend_args=(-Djuno.backend="$backend")
  name="${main##*.}"
  out="$reports/sketches/$name/$backend"
  log="$reports/sketches/$name/$backend-maven.log"
  docker_log="$reports/sketches/$name/$backend-arduino.log"
  mkdir -p "$out"
  if [[ "$backend" == llvm ]]; then
    backend_args+=(-Djuno.llvm.home="$llvm_home")
  fi

  ./mvnw --batch-mode --no-transfer-progress -f juno-examples/pom.xml juno:compile \
    -Djuno.main="$main" -Djuno.board=arduino-uno-r3 "${backend_args[@]}" \
    -Djuno.outputDirectory="$out" > "$log" 2>&1 || { echo "juno:compile failed, see $log" >&2; return 1; }

  sketch="$(find "$out" -mindepth 1 -maxdepth 1 -type d -name "${name}*" -print -quit)"
  [[ -n "$sketch" ]] || { echo "no sketch generated under $out" >&2; return 1; }
  # Mount the output directory, so the sketch is a folder named like its .ino inside it.
  docker run --rm -v "$out:/sketches:ro" "$arduino_cli_image" \
    arduino-cli compile --fqbn arduino:avr:uno "/sketches/$(basename "$sketch")" > "$docker_log" 2>&1 \
    || { echo "arduino-cli compile failed, see $docker_log" >&2; return 1; }

  flash="$(sed -n 's/^Sketch uses \([0-9][0-9]* bytes ([0-9][0-9]*%)\).*/\1/p' "$docker_log")"
  ram="$(sed -n 's/^Global variables use \([0-9][0-9]* bytes ([0-9][0-9]*%)\).*/\1/p' "$docker_log")"
  [[ -n "$flash" && -n "$ram" ]] || { echo "no flash/SRAM report in $docker_log" >&2; return 1; }
  printf 'OK\t%s\t%s\t%s\t%s\n' "$name" "$backend" "$flash" "$ram" >> "$reports/results.tsv"
}

compile_one() {
  local main="$1" name backend
  name="${main##*.}"
  for backend in asm llvm; do
    if ! compile_backend "$main" "$backend"; then
      printf 'FAIL\t%s\t%s\n' "$name" "$backend" >> "$reports/results.tsv"
    fi
  done
  return 0
}

: > "$reports/results.tsv"
export -f compile_backend compile_one
export llvm_home arduino_cli_image reports
printf '%s\n' "${examples[@]}" | xargs -P "$jobs" -I{} bash -c 'compile_one "$@"' _ {}

total="${#examples[@]}"
successful="$(awk -F '\t' '$1 == "OK" { names[$2] = 1; seen[$2 FS $3] = 1 } END { for (name in names) if (seen[name FS "asm"] && seen[name FS "llvm"]) count++; print count + 0 }' "$reports/results.tsv")"
failed="$(grep -c '^FAIL' "$reports/results.tsv" || true)"
{
  echo "### UNO R3 Group 1: ASM versus LLVM"
  echo
  echo "$successful of $total examples compiled with both backends."
  echo
  cat "$reports/results.tsv"
  if [[ "$failed" != 0 ]]; then
    echo
    echo "Failed examples:"
    grep '^FAIL' "$reports/results.tsv" | sed 's/^FAIL\t/- /'
  fi
} | tee "$reports/summary.md"

[[ "$failed" == 0 && "$successful" == "$total" ]]
