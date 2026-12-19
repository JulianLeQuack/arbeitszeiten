#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew lint :core:domain:test testDebugUnitTest assembleDebug
