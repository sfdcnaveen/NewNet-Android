#!/usr/bin/env bash
set -euo pipefail

# Fetches or verifies the latest official yt-dlp zipapp release for bundling in
# app/src/main/res/raw/ytdlp, strictly verifying its SHA-256 checksum against
# yt-dlp's official SHA2-256SUMS release asset.
#
# Usage:
#   ./scripts/update_ytdlp_bundle.sh          # Update res/raw/ytdlp if outdated
#   ./scripts/update_ytdlp_bundle.sh --check  # Fail if bundled yt-dlp is outdated

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
RAW_DIR="$ROOT_DIR/app/src/main/res/raw"
DEST_BIN="$RAW_DIR/ytdlp"
VERSION_FILE="$ROOT_DIR/app/ytdlp-version.txt"
CHECK_ONLY=0

if [[ "${1:-}" == "--check" ]]; then
  CHECK_ONLY=1
fi

LATEST_META="$(curl -fsSL -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")"

LATEST_TAG="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["tag_name"].strip())' <<< "$LATEST_META")"
BIN_URL="$(python3 -c '
import json,sys
data = json.load(sys.stdin)
for a in data.get("assets", []):
    if a.get("name") == "yt-dlp":
        print(a["browser_download_url"])
        break
' <<< "$LATEST_META")"
SUMS_URL="$(python3 -c '
import json,sys
data = json.load(sys.stdin)
for a in data.get("assets", []):
    if a.get("name") == "SHA2-256SUMS":
        print(a["browser_download_url"])
        break
' <<< "$LATEST_META")"

if [[ -z "$LATEST_TAG" || -z "$BIN_URL" || -z "$SUMS_URL" ]]; then
  echo "ERROR: Could not resolve latest yt-dlp release metadata." >&2
  exit 1
fi

if [[ "$BIN_URL" != https://github.com/yt-dlp/yt-dlp/releases/download/* || \
      "$SUMS_URL" != https://github.com/yt-dlp/yt-dlp/releases/download/* ]]; then
  echo "ERROR: Unexpected yt-dlp asset URL origin." >&2
  exit 1
fi

CURRENT_TAG=""
if [[ -f "$VERSION_FILE" ]]; then
  CURRENT_TAG="$(tr -d '[:space:]' < "$VERSION_FILE")"
fi

if [[ -f "$DEST_BIN" && "$CURRENT_TAG" == "$LATEST_TAG" ]]; then
  echo "yt-dlp bundle is up to date ($LATEST_TAG)."
  exit 0
fi

if [[ "$CHECK_ONLY" -eq 1 ]]; then
  echo "OUTDATED: bundled yt-dlp is '${CURRENT_TAG:-none}', latest is '$LATEST_TAG'." >&2
  echo "Run ./scripts/update_ytdlp_bundle.sh to update." >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "Downloading yt-dlp $LATEST_TAG..."
curl -fsSL "$BIN_URL" -o "$TMP_DIR/yt-dlp"
curl -fsSL "$SUMS_URL" -o "$TMP_DIR/SHA2-256SUMS"

EXPECTED_SHA="$(awk '$2 == "yt-dlp" { print $1; exit }' "$TMP_DIR/SHA2-256SUMS")"
if [[ -z "$EXPECTED_SHA" ]]; then
  echo "ERROR: SHA-256 entry for yt-dlp not found in SHA2-256SUMS." >&2
  exit 1
fi

ACTUAL_SHA="$(shasum -a 256 "$TMP_DIR/yt-dlp" | awk '{ print $1 }')"
if [[ "$ACTUAL_SHA" != "$EXPECTED_SHA" ]]; then
  echo "ERROR: SHA-256 mismatch! expected=$EXPECTED_SHA actual=$ACTUAL_SHA" >&2
  exit 1
fi

EMBEDDED_VER="$(python3 -c '
import io, re, sys, zipfile
data = open(sys.argv[1], "rb").read()
idx = data.find(b"PK\x03\x04")
if idx < 0:
    sys.exit("Not a zipapp archive")
with zipfile.ZipFile(io.BytesIO(data[idx:])) as zf:
    text = zf.read("yt_dlp/version.py").decode("utf-8", "ignore")
m = re.search(r"__version__\s*=\s*[\"\x27]([^\"\x27]+)[\"\x27]", text)
print(m.group(1) if m else "")
' "$TMP_DIR/yt-dlp")"

if [[ "$EMBEDDED_VER" != "$LATEST_TAG" ]]; then
  echo "ERROR: Embedded yt-dlp version '$EMBEDDED_VER' does not match tag '$LATEST_TAG'." >&2
  exit 1
fi

mkdir -p "$RAW_DIR"
cp "$TMP_DIR/yt-dlp" "$DEST_BIN"
chmod 644 "$DEST_BIN"
printf '%s\n' "$LATEST_TAG" > "$VERSION_FILE"
echo "Updated $DEST_BIN to yt-dlp $LATEST_TAG (SHA-256 verified: $ACTUAL_SHA)."
