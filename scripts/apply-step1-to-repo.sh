#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -ne 1 ]; then
  echo "Usage: $0 /path/to/metering-aggregation-platform" >&2
  exit 1
fi

TARGET_REPO="$1"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PACKAGE_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

if [ ! -d "$TARGET_REPO/.git" ]; then
  echo "Target path is not a git repository: $TARGET_REPO" >&2
  exit 1
fi

rsync -av --exclude='.git' "$PACKAGE_ROOT/" "$TARGET_REPO/"

echo "Step 1 files copied to $TARGET_REPO"
echo "Review changes, then run:"
echo "  git add ."
echo "  git commit -m 'Add aggregation core skeleton'"
echo "  git push origin main"
