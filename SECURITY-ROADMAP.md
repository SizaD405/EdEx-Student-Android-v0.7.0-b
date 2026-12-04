# Security status

## Implemented in 0.2.0
- AES-256-GCM package decryption compatible with the EdEx Pro WebCrypto envelope.
- PBKDF2-HMAC-SHA256 with 120,000 iterations for package and response encryption.
- National ID matching by SHA-256 digest; plaintext ID is not persisted in the session.
- Encrypted session checkpoints using an Android Keystore AES key.
- Session files live in `noBackupFilesDir`.
- `FLAG_SECURE` enabled on the activity.
- Expiry cleanup for encrypted session checkpoint.

## Required before strict-security production release
1. Ed25519 signature on the teacher-generated manifest and package.
2. Public-key pinning in the student app, with an explicit key-rotation/revocation design.
3. A teacher-controlled response decryption/import path verified end-to-end.
4. A threat-model review for rooted devices, accessibility services, overlays and external capture.
5. Automated tests for package tampering, wrong password, malformed JSON, expired sessions, process death and response round-trip.
6. Release signing via GitHub Secrets or a dedicated secure release environment.
7. App lifecycle/audit policy and serverless offline clock-tampering policy.

AES-GCM authenticates encrypted contents against modification but does not establish who created the package. `FLAG_SECURE` is a deterrent, not a guarantee against external cameras or compromised devices.
