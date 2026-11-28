#!/usr/bin/env bash
# Prefer Temurin 25 LTS for Gradle; Java/Kotlin source and bytecode target is 21.
# Respect a valid caller-provided JAVA_HOME, then check common Windows/Linux installs.
if [[ ! -x "${JAVA_HOME:-}/bin/java" ]]; then
  for candidate in \
    /c/Program\ Files/Eclipse\ Adoptium/jdk-25* \
    "$HOME"/.local/jvm/jdk-25 \
    "$HOME"/.local/jdk-25 \
    "$HOME"/.local/jvm/jdk-21 \
    "$HOME"/.local/jdk-21; do
    if [[ -x "$candidate/bin/java" ]]; then
      JAVA_HOME="$candidate"
      break
    fi
  done
fi
if [[ ! -x "${JAVA_HOME:-}/bin/java" ]]; then
  echo "Temurin 25 (preferred) or JDK 21 was not found; set JAVA_HOME." >&2
  return 1 2>/dev/null || exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"
