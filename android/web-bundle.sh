#!/usr/bin/env bash
# אורז את תוכן המשחק וחותם עליו במפתח של האפליקציה. web-bundle.sh <keystore> <תיקיית יעד>
set -euo pipefail
export KS_PASS
OUT="$(cd "$2" && pwd)"
N=$(sed -n 's/.*static final int NATIVE = \([0-9]*\);.*/\1/p' android/app/src/main/java/com/chaiapps/yeladim/UpdaterPlugin.java)
[ -n "$N" ] || { echo "::error::NATIVE not found"; exit 1; }
if grep -q __APP_VERSION__ www/index.html; then echo "::error::version was not stamped"; exit 1; fi
cp version.json www/version.json
Z="$OUT/web-n$N.zip"; rm -f "$Z"
(cd www && zip -qr -X "$Z" .)
rm www/version.json
KEY="$(mktemp)"; trap 'rm -f "$KEY"' EXIT
openssl pkcs12 -in "$1" -passin env:KS_PASS -nocerts -nodes 2>/dev/null | openssl pkey -out "$KEY"
openssl dgst -sha256 -sign "$KEY" -out "$Z.sig" "$Z"
ls -la "$Z" "$Z.sig"
