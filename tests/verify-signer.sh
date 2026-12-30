#!/usr/bin/env bash
set -euo pipefail
sdk="$ANDROID_HOME/build-tools/35.0.0"
file=app/build/outputs/apk/guide/personal/app-guide-personal.apk
mkdir -p local-signing-kit/lib
cp signer/build/kit/*.jar local-signing-kit/lib/
cp "$file" local-signing-kit/guide-input.apk
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
keytool -genkeypair -keystore "$tmp/test.p12" -storetype PKCS12 -alias vj-local \
    -storepass disposable -keypass disposable -keyalg RSA -validity 1 -dname "CN=Disposable test"
echo disposable | java -cp 'local-signing-kit/lib/*' com.vj.signing.LocalSigner \
  "$file" "$tmp/verified.apk" "$tmp/test.p12"
"$sdk/apksigner" verify --verbose "$tmp/verified.apk"
"$sdk/zipalign" -c -P 16 4 "$tmp/verified.apk"
(cd local-signing-kit && sha256sum guide-input.apk lib/*.jar)
