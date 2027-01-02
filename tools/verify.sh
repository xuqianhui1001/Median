#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
bash tools/static_checks.sh
bash gradlew --no-daemon clean lintDebug lintRelease testDebugUnitTest assembleDebug assembleRelease bundleRelease assembleDebugAndroidTest "$@"
# 增量打包可能在 ZIP 条目间留下旧 DEX。异常时清理打包中间件重建一次。
APK=app/build/outputs/apk/debug/app-debug.apk
if ! python3 tools/check_apk_trailing.py "$APK"; then
  echo '==> debug APK 带残余载荷，清中间件重建一次'
  rm -rf app/build/outputs/apk/debug app/build/intermediates/dex \
         app/build/intermediates/packaged_manifests app/build/intermediates/merged_manifest
  bash gradlew --no-daemon assembleDebug "$@"
  python3 tools/check_apk_trailing.py "$APK"
fi
python3 tools/check_apk_size.py --baseline tools/apk_size_baseline.json
sha256sum app/build/outputs/apk/debug/app-debug.apk app/build/outputs/bundle/release/app-release.aab
echo 'Verification passed.'
