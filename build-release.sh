#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

CHANGELOG="Aggiornamento app Picking Cloud"
MANDATORY="false"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --changelog)
      CHANGELOG="${2:-}"
      shift 2
      ;;
    --mandatory)
      MANDATORY="true"
      shift
      ;;
    -h|--help)
      echo "Uso: ./build-release.sh [--changelog \"Testo novità\"] [--mandatory]"
      exit 0
      ;;
    *)
      echo "Argomento sconosciuto: $1" >&2
      echo "Uso: ./build-release.sh [--changelog \"Testo novità\"] [--mandatory]" >&2
      exit 1
      ;;
  esac
done

if [[ ! -f "keystore.properties" ]]; then
  echo "ERRORE: file keystore.properties non trovato in $SCRIPT_DIR" >&2
  exit 1
fi

VERSION_CODE="$(grep -E '^[[:space:]]*versionCode[[:space:]]+[0-9]+' app/build.gradle | head -n 1 | awk '{print $2}')"
VERSION_NAME="$(grep -E '^[[:space:]]*versionName[[:space:]]+"[^"]+"' app/build.gradle | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/')"

if [[ -z "$VERSION_CODE" || -z "$VERSION_NAME" ]]; then
  echo "ERRORE: impossibile leggere versionCode/versionName da app/build.gradle" >&2
  exit 1
fi

TOOLCHAIN_DIR="/Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain"
if [[ -d "$TOOLCHAIN_DIR" ]]; then
  export JAVA_HOME="$TOOLCHAIN_DIR/jdk/Contents/Home"
  export GRADLE_USER_HOME="$TOOLCHAIN_DIR/gradle-home"
  GRADLE_BIN="$TOOLCHAIN_DIR/gradle/gradle-5.6.4/bin/gradle"
  AAPT2_ARG="-Pandroid.aapt2FromMavenOverride=$TOOLCHAIN_DIR/android-sdk/build-tools/34.0.0/aapt2"
else
  GRADLE_BIN="gradle"
  AAPT2_ARG=""
fi

echo "==> Compilazione APK release firmato v${VERSION_NAME} (build ${VERSION_CODE})..."
if [[ -n "$AAPT2_ARG" ]]; then
  "$GRADLE_BIN" assembleRelease "$AAPT2_ARG"
else
  "$GRADLE_BIN" assembleRelease
fi

SOURCE_APK="app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$SOURCE_APK" ]]; then
  echo "ERRORE: APK release non trovato in $SOURCE_APK" >&2
  exit 1
fi

RELEASE_DIR="$SCRIPT_DIR/releases"
mkdir -p "$RELEASE_DIR"

OTA_FILENAME="pickingcloud-${VERSION_NAME}.bin"
APK_FILENAME="pickingcloud-${VERSION_NAME}.apk"
TARGET_OTA="$RELEASE_DIR/$OTA_FILENAME"
TARGET_APK="$RELEASE_DIR/$APK_FILENAME"
cp "$SOURCE_APK" "$TARGET_OTA"
cp "$SOURCE_APK" "$TARGET_APK"

SHA256="$(shasum -a 256 "$TARGET_OTA" | awk '{print $1}')"
APK_URL="https://picking.cloud/apk/${OTA_FILENAME}"

python3 - "$RELEASE_DIR/version.json" "$VERSION_CODE" "$VERSION_NAME" "$APK_URL" "$CHANGELOG" "$MANDATORY" "$SHA256" <<'PY'
import json
import sys

out_path, version_code, version_name, apk_url, changelog, mandatory, sha256 = sys.argv[1:8]
payload = {
    "versionCode": int(version_code),
    "versionName": version_name,
    "apkUrl": apk_url,
    "changelog": changelog.replace("\\n", "\n"),
    "mandatory": mandatory.lower() == "true",
    "sha256": sha256,
}
with open(out_path, "w", encoding="utf-8") as f:
    json.dump(payload, f, indent=2, ensure_ascii=False)
    f.write("\n")
PY

echo ""
echo "============================================================"
echo "Release v${VERSION_NAME} (build ${VERSION_CODE}) pronta!"
echo "Carica entrambi i file in https://picking.cloud/apk/:"
echo "  1) $TARGET_OTA"
echo "  2) $RELEASE_DIR/version.json"
echo ""
echo "File per prima installazione manuale/USB:"
echo "  - $TARGET_APK"
echo "SHA-256: $SHA256"
echo "============================================================"
