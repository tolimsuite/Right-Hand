# Encryption Rules

These rules apply to encryption, decryption, hashing, signatures, randomness, key management, and related configuration.

## Approved Facilities

- Reuse existing implementations: CryptoFacade, EnvelopeCryptoUtils, and GzipUtils in support, plus the encryption and signing adapters under communal/integration.
- API envelope encryption uses the existing ApiCrypto components and dynamic configuration (enable switch, path rules, keys, and so on). Do not copy a second encryption flow into business code.
- Algorithms, modes, padding, and key formats follow the existing CryptoFacade/EnvelopeCryptoUtils implementation and its verified protocol. Do not change the protocol, reuse an IV, or omit authentication tags.
- Do not add a generic cryptography library. If the existing facade lacks a capability, stop and report it instead of importing a low-level provider API into a business module.

## Prohibited

- Do not use ECB, DES, 3DES, or RC4. Do not select MD5 or SHA-1 for new security purposes.
- Do not hardcode keys, passwords, tokens, or long-lived certificate private keys in source or configuration files.
- Do not catch cryptographic failures and fall back to plaintext, null, or a weaker algorithm.
- Do not log or return plaintext, keys, tokens, authentication tags, or other sensitive material in errors.
- Do not compare secrets, tags, or digests with ordinary equality. Use the existing constant-time facility.

## Required

- Load keys through the existing configuration, database, environment, and key-management flow. Use a unique nonce/IV for each encryption operation.
- Follow the existing envelope format, field names, and error handling. Changing the protocol is a breaking contract change and needs separate review and a migration plan.
- Certificate parsing and signature verification belong in the appropriate adapter and must use approved utilities.

## Review

Confirm the operation uses an approved facility; no new algorithm or mode was introduced; no secrets were hardcoded; and failure paths do not downgrade security or leak sensitive data.
