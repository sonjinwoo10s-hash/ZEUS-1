#!/usr/bin/env bash
set -euo pipefail

chmod +x gradlew
./gradlew ktlintCheck detekt testDebugUnitTest :app:assembleDebug --stacktrace
echo "All local ZEUS CI checks passed!"
