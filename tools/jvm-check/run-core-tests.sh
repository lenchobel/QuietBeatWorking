#!/bin/sh
# Runs the pure-Kotlin unit tests (detector + mute engine) on any computer with `kotlinc` and `java`.
# No Android Studio needed. Useful for a quick check after an AI agent changes the core rules.
set -e
cd "$(dirname "$0")"
SRC=../../app/src
kotlinc shim/org/junit/*.kt shim/Runner.kt \
  $SRC/main/java/app/quietbeat/core/*.kt \
  $SRC/test/java/app/quietbeat/core/*.kt \
  -include-runtime -d /tmp/quietbeat-core-tests.jar
java -cp /tmp/quietbeat-core-tests.jar RunnerKt app.quietbeat.core.AdDetectorTest app.quietbeat.core.MuteEngineTest app.quietbeat.core.HoldPolicyTest
