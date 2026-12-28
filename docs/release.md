# Release procedure

Use semantic versioning for the app version and increase Android versionCode for each installable release. Use tags in the form `v0.1.0`. Keep release candidates and development APKs clearly identified.

1. Confirm the merged commit, successful CI, current dependency advisories, third-party notices, secret scan results, APK installability and the target-device smoke tests.
2. Update the changelog and user-facing documentation. Build the release APK with Gradle and verify archive alignment with Android Build Tools.
3. Sign with the established release identity via Android Build Tools or an authorized signing system. Keep private keys outside Git and verify the resulting signature with `apksigner verify --verbose --print-certs`.
4. Compute SHA-256 for the exact APK, tag the verified commit, and publish the signed artifact and checksums to a GitHub Release. Include feature and compatibility limits. Keep release credentials and private vault contents out of the assets.

A debug-signed APK is suitable for testing. A release signed with a different certificate cannot replace it in place. Use an encrypted backup before uninstalling any build that holds data.
