#!/usr/bin/env bash
# Run the CI checks in a container, so the host needs no Android SDK.
#
# Usage:
#   tool/verify.sh              # ktlint, Android lint, unit tests, debug APKs
#   tool/verify.sh format       # rewrite Kotlin files with ktlint
#   tool/verify.sh shell        # interactive shell in the container
set -euo pipefail

IMAGE=ghcr.io/cirruslabs/android-sdk:36
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SIGNING="$REPO/../.signing/toddler_lock"

# amd64, because the SDK ships aapt2 for x86_64 only and it fails in the arm64 image.
# A named volume keeps the Gradle cache between runs, so repeat builds stay fast.
args=(
  --rm --platform linux/amd64
  -v "$REPO:/app" -w /app
  -v toddler_lock_gradle:/root/.gradle
)
# Without the key folder, the debug build uses the default debug key.
if [[ -d $SIGNING ]]; then
  args+=(-v "$SIGNING:/signing:ro" -e TODDLER_LOCK_SIGNING_DIR=/signing)
fi

case "${1:-check}" in
  check)
    docker run -t "${args[@]}" "$IMAGE" ./gradlew \
      ktlintCheck lint testDebugUnitTest assembleDebug assembleDebugAndroidTest
    echo "APK: $REPO/app/build/outputs/apk/debug/app-debug.apk"
    ;;
  format)
    docker run -t "${args[@]}" "$IMAGE" ./gradlew ktlintFormat
    ;;
  shell)
    docker run -it "${args[@]}" "$IMAGE" bash
    ;;
  *)
    echo "usage: $0 [check|format|shell]" >&2
    exit 2
    ;;
esac
