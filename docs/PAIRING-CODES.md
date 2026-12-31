# Pairing code (planned 0.1.9)
Owner requests 6-character activation on TV instead of exposing the 44-character WireGuard public key.
- Device generates its WireGuard keys locally; private key never leaves it.
- A TLS enrollment service receives the public key only and returns a random six-character code, valid ten minutes. Code is a handle, not a password or paid entitlement.
- Authorized administrator/account holder approves the specific pending device after authenticating, using the code. Limit attempts and requests, protect against abuse and cross-account enrollment, verify device intent and entitlement. No unauthenticated lookup or automatic VPN access via guessing a code.
- Allocate a unique WireGuard address pair on server only after validation; do not overwrite existing peer. Confirm registration to that device via a separate high-entropy secret enrollment token over TLS. Never use a short code as the status polling token.
- Existing device profile, working 0.1.5, production VPS, signing and payment settings untouched. This branch adds only a tested database primitive, not a deployed enrollment service or APK. Android integration requires an actual HTTPS service endpoint, authenticated admin workflow and address allocation. Keep full public-key manual developer fallback until then.
