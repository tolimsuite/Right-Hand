# Cryptography and Secret Handling Rules

These rules apply to hashing, message authentication, encryption, digital signatures, random
generation, keys, and secrets.

## Current Project

- There is no shared cryptography facade and no cryptography dependency outside the JDK. Current
  code uses JDK facilities directly: SHA-256 for content/storage fingerprints, HMAC-SHA256 in
  `NotificationWebhookSigner` for webhook signatures, and `SecureRandom` for browser-login state
  and realtime tickets.
- The notification webhook signing secret comes from configuration
  (`right-hand.notification.webhook-signing-secret`). A blank value means unsigned deliveries;
  never log, return, or commit the secret.
- Do not add an external cryptography library or a new key-management integration without an
  explicit architectural decision recorded in `AGENTS.md` and this rule in the same change.

## Required

- Use JDK-standard, well-reviewed algorithms and provider implementations; do not implement or
  copy algorithms, modes, or padding.
- Use SHA-256 or stronger for integrity/fingerprint hashing. Never use MD5, SHA-1, DES, 3DES,
  RC4, or ECB mode for a security purpose.
- Use constant-time comparison (`MessageDigest.isEqual` or the framework equivalent) for
  secrets, tags, and digests, never ordinary equality.
- Use `SecureRandom` for tokens, nonces, and secret material; never `Random` or predictable
  seeds.
- For new symmetric encryption, use an AEAD algorithm (for example AES-256-GCM or
  ChaCha20-Poly1305), a unique never-reused nonce per operation, and a configured key source.
- Obtain secrets from configuration/environment or a secret manager. Never hardcode keys,
  passwords, or tokens in source or committed configuration.
- Do not catch a cryptographic failure and continue with a fallback value or weaker algorithm.
- Treat plaintext and key material as sensitive: never log them or include them in error
  messages.
- Configure TLS trust through the JDK or the approved SDK/client; do not install a custom trust
  manager in application code. Parsing a certificate to extract public key material belongs only
  in the integration adapter that needs it (`ComputeNodeCertificateInspector`).

## Review

- Confirm the operation uses a standard JDK/SDK facility and no weak algorithm, hardcoded secret,
  or insecure fallback was added.
- Confirm secrets and derived keys never appear in logs, responses, exceptions, or fixtures.
- If a new cryptographic requirement cannot be met by the current approach, stop and record the
  decision before adding a library or facade.
