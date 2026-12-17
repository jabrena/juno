#!/usr/bin/env bash

set -euo pipefail

if [[ "$EVENT_NAME" != push || "$REF_TYPE" == tag ]]; then
  changed_files="__full__"
  full=true
elif [[ -n "$PUSH_BEFORE" && "$PUSH_BEFORE" != 0000000000000000000000000000000000000000 ]]; then
  changed_files="$(git diff --name-only "$PUSH_BEFORE" "$GITHUB_SHA")"
  full=false
else
  # A new branch has no previous push: compare every commit since it left the default branch, not just the tip.
  base="$(git merge-base "origin/$DEFAULT_BRANCH" "$GITHUB_SHA")"
  changed_files="$(git diff --name-only "$base" "$GITHUB_SHA")"
  full=false
fi

changed() {
  grep -Eq "$1" <<<"$changed_files"
}

if changed '^(\.github/|pom.xml|\.mvn/|juno-api/|juno-compiler/|juno-maven-plugin/|juno-ai/|juno-third-parties/|juno-examples/pom.xml|juno-examples/src/test/)'; then
  full=true
fi

java=false
kotlin=false
scala=false
clojure=false
groovy=false
if changed '^juno-examples/src/main/java/io/github/jabrena/juno/language/'; then java=true; fi
if changed '^juno-examples/src/main/kotlin/io/github/jabrena/juno/language/kotlin/'; then kotlin=true; fi
if changed '^juno-examples/src/main/scala/io/github/jabrena/juno/language/scala/'; then scala=true; fi
if changed '^juno-examples/src/main/clojure/io/github/jabrena/juno/language/clojure/'; then clojure=true; fi
if changed '^juno-examples/src/main/groovy/io/github/jabrena/juno/language/groovy/'; then groovy=true; fi

if [[ "$full" == true ]]; then
  java=true
  kotlin=true
  scala=true
  clojure=true
  groovy=true
  board_scope=all
  other_arduino=true
  arduino_languages='["full","kotlin","scala","clojure","groovy"]'
else
  board_scope=representative
  arduino_languages='['
  separator=''
  for language in kotlin scala clojure groovy; do
    if [[ "${!language}" == true ]]; then
      arduino_languages+="${separator}\"$language\""
      separator=,
    fi
  done
  arduino_languages+=']'
  if [[ -n "$separator" ]]; then
    other_arduino=true
  else
    other_arduino=false
    arduino_languages='["none"]'
  fi
fi

arduino=false
if [[ "$java" == true || "$kotlin" == true || "$scala" == true || "$clojure" == true || "$groovy" == true ]]; then
  arduino=true
fi

{
  echo "full=$full"
  echo "java=$java"
  echo "kotlin=$kotlin"
  echo "scala=$scala"
  echo "clojure=$clojure"
  echo "groovy=$groovy"
  echo "arduino=$arduino"
  echo "other_arduino=$other_arduino"
  echo "board_scope=$board_scope"
  echo "arduino_languages=$arduino_languages"
} >> "$GITHUB_OUTPUT"
