#!/usr/bin/env bash
# One-time setup of the release signing key, needed for in-app updates: Android installs an update
# only if it is signed with the same key as the installed app.
#
# Run it on your own computer. Needs: keytool (any JDK) and the GitHub CLI signed in (gh auth login).
# It creates the key in ~/.android-keys/scrabble-lens (outside the repo), stores it in the GitHub
# secrets that CI uses, and starts a build. BACK UP THAT FOLDER: without the key, installed apps
# can't be updated any more.
set -euo pipefail

REPO="${1:-filiprak/scrabble-lens}"
DIR="$HOME/.android-keys/scrabble-lens"
STORE="$DIR/scrabble-lens-release.jks"
PROPS="$DIR/keystore.properties"
ALIAS=scrabble-lens

command -v keytool >/dev/null || { echo "keytool not found: install a JDK first" >&2; exit 1; }
gh auth status >/dev/null || { echo "Sign in first: gh auth login" >&2; exit 1; }

if [ -f "$STORE" ] && [ -f "$PROPS" ]; then
    echo "Using the existing key in $DIR"
    PASSWORD=$(sed -n 's/^storePassword=//p' "$PROPS")
elif [ -e "$STORE" ] || [ -e "$PROPS" ]; then
    echo "$DIR holds only half of the key setup; restore it from your backup" >&2
    exit 1
else
    umask 077
    mkdir -p "$DIR"
    PASSWORD=$(LC_ALL=C od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
    export PASSWORD
    keytool -genkeypair -keystore "$STORE" -storetype PKCS12 -alias "$ALIAS" -keyalg RSA -keysize 4096 \
        -validity 20000 -dname "CN=Scrabble Lens" -storepass:env PASSWORD -keypass:env PASSWORD
    printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=%s\nkeyPassword=%s\n' \
        "$STORE" "$PASSWORD" "$ALIAS" "$PASSWORD" > "$PROPS"
fi

base64 < "$STORE" | tr -d '\n' | gh secret set SCRABBLE_LENS_KEYSTORE_BASE64 --repo "$REPO"
printf %s "$PASSWORD" | gh secret set SCRABBLE_LENS_KEYSTORE_PASSWORD --repo "$REPO"
printf %s "$ALIAS" | gh secret set SCRABBLE_LENS_KEY_ALIAS --repo "$REPO"
printf %s "$PASSWORD" | gh secret set SCRABBLE_LENS_KEY_PASSWORD --repo "$REPO"
gh workflow run android.yml --repo "$REPO" --ref main

echo "Done. When the build finishes, the app is at https://github.com/$REPO/releases/tag/latest"
echo "Back up $DIR now."
