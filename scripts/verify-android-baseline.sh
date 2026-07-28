#!/usr/bin/env bash
(
  set -euo pipefail

  SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
  REPO="$(cd -- "$SCRIPT_DIR/.." && pwd -P)"

  cd "$REPO"

  test "$(git rev-parse --show-toplevel)" = "$REPO"
  test -x ./gradlew
  test -f gradle/wrapper/gradle-wrapper.jar
  test -f gradle/wrapper/gradle-wrapper.properties
  test -f app/build.gradle.kts
  test -f app/google-services.json

  forbidden_tracked="$({
    git ls-files -- '*.iml' 'local.properties' '*.apk' '*.aab' '*.jks' '*.keystore' '*.p12' '*.pfx' '*.pem' '*.key'
  } || true)"

  if test -n "$forbidden_tracked"; then
    printf '%s\n' 'Forbidden generated or protected files are tracked:' >&2
    printf '%s\n' "$forbidden_tracked" >&2
    exit 1
  fi

  if ! grep -Fq 'optionalStringProp("REMIHUB_KEYSTORE_PATH")' app/build.gradle.kts; then
    printf '%s\n' 'The release keystore path is not externalized through REMIHUB_KEYSTORE_PATH.' >&2
    exit 1
  fi

  if grep -Eq 'storeFile[[:space:]]*=[[:space:]]*file\([[:space:]]*"[^"]+"' app/build.gradle.kts; then
    printf '%s\n' 'A literal release keystore path remains in app/build.gradle.kts.' >&2
    exit 1
  fi

  if grep -RIn --exclude-dir=build --exclude='*.jar' \
      -E 'REMIHUB_API_KEY|X-RemiHub-Key' app >/dev/null; then
    printf '%s\n' 'Legacy static API authentication remains in Android source.' >&2
    exit 1
  fi

  if ! grep -Fq 'implementation("com.google.firebase:firebase-auth:22.3.1")' app/build.gradle.kts; then
    printf '%s\n' 'The approved Firebase Authentication dependency is missing.' >&2
    exit 1
  fi

  VERSION_CODE="${RELEASE_VERSION_CODE:-1}"
  VERSION_MAJOR="${RELEASE_VERSION_MAJOR:-0}"
  VERSION_MINOR="${RELEASE_VERSION_MINOR:-0}"
  VERSION_PATCH="${RELEASE_VERSION_PATCH:-0}"

  for value in "$VERSION_CODE" "$VERSION_MAJOR" "$VERSION_MINOR" "$VERSION_PATCH"; do
    case "$value" in
      ''|*[!0-9]*)
        printf 'Version values must be non-negative integers; got %q\n' "$value" >&2
        exit 1
        ;;
    esac
  done

  git diff --check

  ./gradlew \
    --offline \
    --no-daemon \
    --console=plain \
    -PRELEASE_VERSION_CODE="$VERSION_CODE" \
    -PRELEASE_VERSION_MAJOR="$VERSION_MAJOR" \
    -PRELEASE_VERSION_MINOR="$VERSION_MINOR" \
    -PRELEASE_VERSION_PATCH="$VERSION_PATCH" \
    :app:testDebugUnitTest \
    :app:lintDebug \
    :app:assembleDebug

  APK="$REPO/app/build/outputs/apk/debug/app-debug.apk"
  test -s "$APK"

  printf '\n%s\n' '--- Debug APK SHA-256 ---'
  sha256sum "$APK"

  UNIT_TEST_SOURCE_COUNT="$({
    find app/src/test -type f \( -name '*.kt' -o -name '*.java' \) -print 2>/dev/null
  } | wc -l)"

  printf '\nunit_test_source_count=%s\n' "$UNIT_TEST_SOURCE_COUNT"
  if test "$UNIT_TEST_SOURCE_COUNT" -eq 0; then
    printf '%s\n' 'Authentication cutover requires substantive unit-test sources.' >&2
    exit 1
  fi
)
