# Build, install and test

Install JDK 21, the Android SDK Platform 36, Build Tools 37.0.0, and platform-tools. Set `ANDROID_HOME` and `JAVA_HOME` to those installations. The checked-in Gradle Wrapper pins the distribution and SHA-256. Run from `Finance Control`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:assembleRelease
```

On Windows use `gradlew.bat`. The connected tests need an Android 11+ emulator or USB device. Install a development APK with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Development builds use the Android debug signature. Set up a device credential in Android settings, open Finance Control and unlock the vault. On a dedicated test emulator, use synthetic names, accounts and transactions.

Unit tests exercise decimal precision, transfers, refunds, CSV escaping and duplicates. Instrumented tests cover opening an encrypted database, idempotency, reopening, encrypted backup integrity and transactional restore. Smoke-test lock and unlock, multiple currency balances, expiration after returning from the background, no-network operation, redaction of system screenshots, failure messages and accessible navigation on a dedicated test device.

Use the encrypted backup for lossless transfer. CSV import expects UTF-8 with the exact five-column header `date,type,amount,description,category`, ISO dates and a positive amount for `INCOME` or `EXPENSE`. CSV export is a different, readable transaction report with additional columns.
