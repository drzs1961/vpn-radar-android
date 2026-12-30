#!/usr/bin/env bash
# Run only in your own trusted development environment. Never commit the key.
set -euo pipefail
umask 077
repo=drzs1961/vpn-radar-android
branch=development/0.1.6
for cmd in gh keytool openssl base64; do command -v "$cmd" >/dev/null || { echo "Missing tool: $cmd"; exit 1; }; done
gh auth status >/dev/null
dir="$HOME/.vpn-radar-signing"
mkdir -p "$dir"
chmod 700 "$dir"
key="$dir/vpn-radar.p12"
if [[ ! -e "$key" ]]; then
  existing=$(gh secret list --repo "$repo" --json name --jq '.[].name')
  if grep -q '^VPN_RADAR_SIGNING_' <<< "$existing"; then
    echo "Signing secrets already exist. Restore your original keystore instead of generating a new one."
    exit 1
  fi
fi
read -r -s -p "Keystore password (minimum 12 characters): " VPN_RADAR_SIGNING_PASSWORD
echo
[[ ${#VPN_RADAR_SIGNING_PASSWORD} -ge 12 ]] || { echo "Password too short."; exit 1; }
if [[ ! -e "$key" ]]; then
  read -r -s -p "Repeat password: " confirm
  echo
  [[ "$confirm" == "$VPN_RADAR_SIGNING_PASSWORD" ]] || { echo "Passwords do not match."; exit 1; }
  unset confirm
fi
export VPN_RADAR_SIGNING_PASSWORD
trap 'unset VPN_RADAR_SIGNING_PASSWORD' EXIT
if [[ ! -e "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass:env VPN_RADAR_SIGNING_PASSWORD -alias vpnradar -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=VPN Radar, O=VPN Radar"
fi
chmod 600 "$key"
fingerprint=$(keytool -exportcert -keystore "$key" -storetype PKCS12 -storepass:env VPN_RADAR_SIGNING_PASSWORD -alias vpnradar | openssl dgst -sha256 -r | awk '{print $1}')
[[ "$fingerprint" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid certificate fingerprint"; exit 1; }
existing_fingerprint=$(gh variable list --repo "$repo" --json name,value --jq '.[] | select(.name=="VPN_RADAR_SIGNING_CERT_SHA256") | .value')
if [[ -n "$existing_fingerprint" && "$existing_fingerprint" != "$fingerprint" ]]; then
  echo "This key does not match the pinned signing certificate; refusing to overwrite secrets."
  exit 1
fi
echo "Certificate SHA-256: $fingerprint"
echo "Keep an encrypted backup of $key and its password separately. This key is required for all future updates."
read -r -p "Upload this encrypted keystore and its password to GitHub Actions secrets in $repo? Type YES: " approve
[[ "$approve" == YES ]] || exit 1
base64 < "$key" | tr -d '\r\n' | gh secret set VPN_RADAR_SIGNING_KEYSTORE --repo "$repo"
printf '%s' "$VPN_RADAR_SIGNING_PASSWORD" | gh secret set VPN_RADAR_SIGNING_PASSWORD --repo "$repo"
gh variable set VPN_RADAR_SIGNING_CERT_SHA256 --repo "$repo" --body "$fingerprint"
unset VPN_RADAR_SIGNING_PASSWORD
gh workflow run android.yml --repo "$repo" --ref "$branch" -f stable_signing=true
echo "Signed build requested. Check https://github.com/$repo/actions"
