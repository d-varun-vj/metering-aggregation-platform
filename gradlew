#!/usr/bin/env sh
set -eu

APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROPERTIES_FILE="$APP_HOME/gradle/wrapper/gradle-wrapper.properties"

if [ ! -f "$PROPERTIES_FILE" ]; then
  echo "Missing $PROPERTIES_FILE" >&2
  exit 1
fi

prop() {
  key="$1"
  grep "^${key}=" "$PROPERTIES_FILE" | sed "s/^${key}=//" | tail -n 1
}

unescape_url() {
  printf '%s' "$1" | sed 's#\\:#:#g'
}

DISTRIBUTION_URL=$(unescape_url "$(prop distributionUrl)")
DISTRIBUTION_SHA=$(prop distributionSha256Sum || true)
DIST_FILE=$(basename "$DISTRIBUTION_URL")
DIST_NAME=${DIST_FILE%-bin.zip}

if [ "${GRADLE_USER_HOME:-}" = "" ]; then
  GRADLE_USER_HOME="$HOME/.gradle"
fi

DIST_ROOT="$GRADLE_USER_HOME/wrapper/dists/$DIST_NAME"
ZIP_FILE="$DIST_ROOT/$DIST_FILE"
EXTRACTED_DIR="$DIST_ROOT/$DIST_NAME"
GRADLE_BIN="$EXTRACTED_DIR/bin/gradle"

verify_sha256() {
  file="$1"
  expected="$2"
  if [ -z "$expected" ]; then
    return 0
  fi
  if command -v sha256sum >/dev/null 2>&1; then
    actual=$(sha256sum "$file" | awk '{print $1}')
  elif command -v shasum >/dev/null 2>&1; then
    actual=$(shasum -a 256 "$file" | awk '{print $1}')
  else
    echo "WARNING: no sha256sum or shasum found; skipping Gradle distribution checksum verification." >&2
    return 0
  fi
  if [ "$actual" != "$expected" ]; then
    echo "Gradle distribution checksum mismatch." >&2
    echo "Expected: $expected" >&2
    echo "Actual:   $actual" >&2
    exit 1
  fi
}

download() {
  url="$1"
  output="$2"
  if command -v curl >/dev/null 2>&1; then
    curl --fail --location --retry 3 --output "$output" "$url"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$output" "$url"
  else
    echo "curl or wget is required to download Gradle." >&2
    exit 1
  fi
}

extract_zip() {
  zip="$1"
  dest="$2"
  if command -v unzip >/dev/null 2>&1; then
    unzip -q "$zip" -d "$dest"
  elif command -v python3 >/dev/null 2>&1; then
    python3 - "$zip" "$dest" <<'PY'
import sys, zipfile
zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])
PY
  else
    echo "unzip or python3 is required to extract Gradle." >&2
    exit 1
  fi
}

if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$DIST_ROOT"
  if [ ! -f "$ZIP_FILE" ]; then
    echo "Downloading Gradle from $DISTRIBUTION_URL"
    download "$DISTRIBUTION_URL" "$ZIP_FILE"
  fi
  verify_sha256 "$ZIP_FILE" "$DISTRIBUTION_SHA"
  rm -rf "$EXTRACTED_DIR"
  extract_zip "$ZIP_FILE" "$DIST_ROOT"
  chmod +x "$GRADLE_BIN"
fi

exec "$GRADLE_BIN" "$@"
