#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
out=app/build/outputs/apk/offline/release
mkdir -p cart-input
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp "$out/app-offline-release.apk" "$tmp/checked.apk"
"$sdk/apksigner" verify --verbose "$tmp/checked.apk"
gradle --no-daemon :app:assembleOfflineRelease
cp "$out/app-offline-release-unsigned.apk" cart-input/agent-offline-unsigned.apk
cd cart-input
"$sdk/aapt" dump badging agent-offline-unsigned.apk > "$tmp/app"
grep "^package: name='com.vj.agent.offline'" "$tmp/app"
grep "^application-label:'VJ Agent Private'" "$tmp/app"
if grep -Eq 'application-debuggable|android.permission.INTERNET|android.permission.SYSTEM_ALERT_WINDOW' "$tmp/app"; then exit 1; fi
"$sdk/zipalign" -c -P 16 4 agent-offline-unsigned.apk
python3 - "$tmp/checked.apk" <<'PY'
from zipfile import ZipFile
import sys
with ZipFile(sys.argv[1]) as a, ZipFile('agent-offline-unsigned.apk') as b:
    for entry in b.namelist():
        assert a.read(entry)==b.read(entry),entry
    assert not any(not s.startswith('META-INF/') for s in set(a.namelist())-set(b.namelist()))
    assert 'android.permission.BIND_ACCESSIBILITY_SERVICE'.encode('utf-16le') in b.read('AndroidManifest.xml')
print('PASS: unsigned offline release payload matches the tested installation')
PY
sha256sum agent-offline-unsigned.apk
