#!/usr/bin/env bash
# פותח את מפתח החתימה, או יוצר אותו בבנייה הראשונה ושומר אותו מוצפן בפרויקט.
set -euo pipefail
P="$(printf '%s' "${KEYSTORE_PASS:-}" | tr -d ' \r\n\t')"
[ -n "$P" ] || { echo "::error::חסר הסוד KEYSTORE_PASS"; exit 1; }
[ "${#P}" -ge 12 ] || { echo "::error::הסיסמה KEYSTORE_PASS קצרה מדי, צריך לפחות 12 תווים"; exit 1; }
echo "::add-mask::$P"
export P
K="$RUNNER_TEMP/release.jks"; ENC=android/release.jks.enc
if [ -f "$ENC" ]; then
  openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -in "$ENC" -out "$K" -pass env:P 2>/dev/null \
    || { echo "::error::הסיסמה KEYSTORE_PASS לא תואמת למפתח השמור"; exit 1; }
else
  keytool -genkeypair -keystore "$K" -storetype PKCS12 -alias yeladim -keyalg RSA -keysize 3072 -validity 12000 \
    -dname "CN=Mischakei Yeladim, O=Chai Apps, C=IL" -storepass:env P -keypass:env P
  openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -in "$K" -out "$ENC" -pass env:P
  git config user.name "github-actions[bot]"
  git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
  git add "$ENC"; git commit -qm "מפתח חתימה (מוצפן)"; git push -q origin HEAD:main
fi
keytool -list -keystore "$K" -storepass:env P -alias yeladim >/dev/null
echo "KS_PASS=$P" >> "$GITHUB_ENV"
