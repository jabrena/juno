#!/usr/bin/env bash
# Compiles every juno-examples program that declares the Nano ESP32 with the LLVM backend (juno:compile only, no
# arduino-cli), in parallel, and fails when one does not compile. Run from the repository root after the reactor is
# installed and juno-examples is compiled.
# usage: llvm-compile-examples.sh <llvm home> <report directory> [parallel jobs]
set -euo pipefail

llvm_home="$1"
reports="$2"
jobs="${3:-4}"
mkdir -p "$reports"
root="$(pwd)"

(cd juno-examples/src/main/java \
  && grep -rl "ArduinoNanoEsp32Board.class" . | xargs grep -l "static void main" \
  | sed 's|^\./||; s|\.java$||; s|/|.|g' | LC_ALL=C sort) > "$reports/examples.txt"

compile_one() {
  local main="$1" name model
  name="${main##*.}"
  case "$main" in
    *ConnectFour*) model=CONNECT_FOUR.JEV ;;
    *) model=TIC_TAC_TOE.JEV ;;
  esac
  if ./mvnw --batch-mode --no-transfer-progress -f juno-examples/pom.xml juno:compile \
      -Djuno.main="$main" -Djuno.board=arduino-nano-esp32 -Djuno.backend=llvm -Djuno.llvm.home="$llvm_home" \
      -Djuno.lm.model="$root/juno-ai/juno-models/src/main/resources/lm/JUNO.BIN" \
      -Djuno.dm.model="$root/juno-ai/juno-models/src/main/resources/dm/$model" \
      > "$reports/$name.log" 2>&1; then
    echo "OK $main"
  else
    echo "FAIL $main"
  fi
}
export -f compile_one
export llvm_home reports root

xargs -P "$jobs" -I{} bash -c 'compile_one "$@"' _ {} < "$reports/examples.txt" | LC_ALL=C sort > "$reports/results.txt"

total="$(wc -l < "$reports/examples.txt" | tr -d ' ')"
failed="$(grep -c '^FAIL' "$reports/results.txt" || true)"
{
  echo "### LLVM backend: Nano ESP32 examples"
  echo
  echo "$((total - failed)) of $total compile with \`-Djuno.backend=llvm\`."
  if [[ "$failed" != 0 ]]; then
    echo
    grep '^FAIL' "$reports/results.txt" | sed 's/^FAIL /- /'
  fi
} | tee "$reports/summary.md"

[[ "$failed" == 0 ]]
