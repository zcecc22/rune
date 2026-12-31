#!/usr/bin/env bash
# Generate Rune's release signing key. Run once, then back up the whole output folder.
# If the key is lost, no update can ever be installed over an existing install.
#
#   tools/gen-signing-key.sh [output-dir]     (default: ~/.local/share/rune-signing)
set -euo pipefail
umask 077

DIR="${1:-$HOME/.local/share/rune-signing}"
JKS="$DIR/rune-release.jks"
PASS="$DIR/rune-release.password"
ALIAS="rune"

command -v keytool >/dev/null || { echo "keytool not found (install a JDK)" >&2; exit 1; }
command -v openssl >/dev/null || { echo "openssl not found" >&2; exit 1; }
if [ -e "$JKS" ]; then
  echo "$JKS already exists. Refusing to overwrite a signing key." >&2
  exit 1
fi

mkdir -p "$DIR"
chmod 700 "$DIR"

# PKCS12 uses one password for the store and the key. Hex is safe in env vars and secrets.
openssl rand -hex 32 > "$PASS"

# Passwords are read from the file, so they never appear in the process list or shell history.
keytool -genkeypair \
  -keystore "$JKS" -storetype PKCS12 \
  -storepass:file "$PASS" -keypass:file "$PASS" \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Rune" >/dev/null

base64 -w0 "$JKS" > "$JKS.base64"
chmod 600 "$JKS" "$PASS" "$JKS.base64"

SHA256=$(keytool -list -v -keystore "$JKS" -storepass:file "$PASS" -alias "$ALIAS" \
  | sed -n 's/^[[:space:]]*SHA256:[[:space:]]*//p')
echo "$SHA256" > "$DIR/rune-release.sha256"

cat <<EOF
Created in $DIR:
  rune-release.jks         the signing key: BACK THIS UP
  rune-release.password    its password:    BACK THIS UP
  rune-release.jks.base64  for the GitHub secret
  rune-release.sha256      certificate fingerprint

Add these in GitHub: zcecc22/rune, Settings > Secrets and variables > Actions.
  Secret   RUNE_RELEASE_KEYSTORE_BASE64  = contents of rune-release.jks.base64
  Secret   RUNE_RELEASE_STORE_PASSWORD   = contents of rune-release.password
  Secret   RUNE_RELEASE_KEY_PASSWORD     = contents of rune-release.password
  Secret   RUNE_RELEASE_KEY_ALIAS        = $ALIAS
  Variable RUNE_CERT_SHA256              = $SHA256

Copy a value with:  xclip -sel clip < "$JKS.base64"   (or wl-copy < ...)
EOF
