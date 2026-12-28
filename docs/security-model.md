# Security model

## Local vault

The ledger runs in SQLCipher via Room. A random database passphrase is wrapped using AES-GCM with an Android Keystore key requiring a recent strong biometric or device-credential authentication. The encrypted key envelope is written atomically in app-private storage. The database opens after BiometricPrompt succeeds. A user can lock the vault manually. Returning after at least 60 seconds in the background also requires authentication. The window uses Android screenshot and recents protections. Android platform backup is disabled and extraction rules exclude relevant storage for cloud backup and device transfer.

## Data exchange and recovery

System document selection grants access to the chosen document. CSV import has size and count limits and previews duplicates before one bulk update. Readable CSV exports contain financial data and escape cells that could be interpreted as spreadsheet formulas. Encrypted backups use an independent password with PBKDF2-HMAC-SHA-256 (600,000 iterations), a random 128-bit salt and AES-256-GCM with a fresh 96-bit nonce. The header is authenticated and the format version is checked before transactional restore.

The device key is tied to the Android installation. Export an encrypted backup and retain its password to recover after a reinstall, reset, lock-screen credential reset, or device loss. Full local deletion uses Android's clear-app-data operation after confirmation. Files exported to another provider remain in the destination controlled by the user.

## Scope

A compromised OS, compromised credentials, an already-unlocked process, an external photograph, or a weak backup password can expose data. Hardware-backed Keystore properties vary across devices. The app itself requests no network permission. No MASVS certification or independent penetration test has been completed.

[Android Keystore](https://developer.android.com/privacy-and-security/keystore) · [OWASP MASVS](https://mas.owasp.org/MASVS/) · [SQLCipher for Android](https://github.com/sqlcipher/sqlcipher-android)
