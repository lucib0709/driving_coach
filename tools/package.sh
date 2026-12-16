#!/usr/bin/env bash
set -euo pipefail
mkdir -p build/delivery
cp app/build/outputs/apk/debug/app-debug.apk build/delivery/coach-debug.apk
cd build/delivery
apksigner verify --verbose --print-certs coach-debug.apk
sha256sum coach-debug.apk > SHA256SUMS
jq -n --arg sha "$GITHUB_SHA" --arg run "$GITHUB_RUN_ID" \
    --arg version "$(apkanalyzer manifest version-name coach-debug.apk)" \
    --arg code "$(apkanalyzer manifest version-code coach-debug.apk)" \
    --arg id "$(apkanalyzer manifest application-id coach-debug.apk)" \
    '{sha:$sha,run:$run,versionName:$version,versionCode:$code,applicationId:$id,signing:"ephemeral debug, disposable first install only"}' > build-info.json
