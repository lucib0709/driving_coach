#!/usr/bin/env bash
set -euo pipefail
release=app/build/outputs/apk/release/app-release-unsigned.apk
test -f "$release"
mkdir -p build/delivery
cp app/build/outputs/apk/debug/app-debug.apk build/delivery/coach-debug.apk
# Record the unsigned release build as evidence only. It is hashed here and is never copied into the delivered files.
release_sha=$(sha256sum "$release" | cut -d' ' -f1)
release_size=$(stat -c %s "$release")
release_version=$(apkanalyzer manifest version-name "$release")
release_code=$(apkanalyzer manifest version-code "$release")
release_id=$(apkanalyzer manifest application-id "$release")
release_permissions=$(apkanalyzer manifest permissions "$release" | sort | jq -R . | jq -s -c .)
cd build/delivery
apksigner verify --verbose --print-certs coach-debug.apk
sha256sum coach-debug.apk > SHA256SUMS
jq -n --arg sha "$GITHUB_SHA" --arg run "$GITHUB_RUN_ID" \
    --arg version "$(apkanalyzer manifest version-name coach-debug.apk)" \
    --arg code "$(apkanalyzer manifest version-code coach-debug.apk)" \
    --arg id "$(apkanalyzer manifest application-id coach-debug.apk)" \
    --arg rsha "$release_sha" --arg rsize "$release_size" --arg rversion "$release_version" \
    --arg rcode "$release_code" --arg rid "$release_id" --argjson rperms "$release_permissions" \
    '{sha:$sha,run:$run,versionName:$version,versionCode:$code,applicationId:$id,signing:"ephemeral debug, disposable first install only",
      unsignedRelease:{sha256:$rsha,bytes:($rsize|tonumber),versionName:$rversion,versionCode:$rcode,applicationId:$rid,permissions:$rperms,
        status:"evidence only, not signed, not installable, not delivered"}}' > build-info.json
