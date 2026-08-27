#!/usr/bin/env bash
# Pin Gradle/Android builds to Temurin 21 LTS (stable for AGP + Kotlin).
# Compile target stays 17 via toolchain; JVM that runs Gradle is 21.
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/jvm/jdk-21}"
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
  JAVA_HOME="$HOME/.local/jdk-21"
fi
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
  JAVA_HOME="$HOME/.jdks/jdk-17.0.20+8"
fi
export PATH="$JAVA_HOME/bin:$PATH"
