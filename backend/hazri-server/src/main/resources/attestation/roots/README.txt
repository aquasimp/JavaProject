Android Hardware Key Attestation Trust Anchors
================================================

Source: https://android.googleapis.com/attestation/root
(Also see certificate revocation status feed: https://android.googleapis.com/attestation/status)

Files:
- google_rsa_root.pem     : Google Hardware Attestation Root (RSA-4096)
- google_ec_p384_root.pem : Google Remote Key Provisioning Root (EC P-384)

Refresh instructions:
Run in PowerShell or bash to inspect/update roots against Google's live endpoint:
  curl -fsSL https://android.googleapis.com/attestation/root
Parse the JSON array and write each PEM entry to its `.pem` file in this directory.
