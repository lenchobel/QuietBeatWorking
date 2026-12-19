#!/bin/sh
# Runs the pure-Kotlin unit tests (detector + mute engine) on any computer with `kotlinc` and `java`.
# No Android Studio needed. Useful for a quick check after an AI agent changes the core rules.
set -e
cd "$(dirname "$0")"
SRC=../../app/src
kotlinc shim/org/junit/*.kt shim/Runner.kt \
  $SRC/main/java/io/github/lenchobel/beatveil/core/*.kt \
  $SRC/test/java/io/github/lenchobel/beatveil/core/*.kt \
  -include-runtime -d /tmp/beatveil-core-tests.jar
java -cp /tmp/beatveil-core-tests.jar RunnerKt io.github.lenchobel.beatveil.core.AdDetectorTest io.github.lenchobel.beatveil.core.MuteEngineTest io.github.lenchobel.beatveil.core.HoldPolicyTest
