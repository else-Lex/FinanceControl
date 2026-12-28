# Third-party notices

The Finance Control source and its original app mark are provided under Apache License 2.0. AndroidX libraries are distributed under their respective Android Open Source Project license notices. Kotlin and kotlinx.coroutines are published under Apache License 2.0. The SQLCipher for Android license is bundled in `assets/licenses/sqlcipher-android.txt`. SQLite core is public domain. JUnit 4 is used in tests.

For the exact dependency set of a build, run `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` from the Android project. Inspect the resolved AAR and JAR license metadata when updating dependencies and preserve the applicable notices in distributed binaries. Use the upstream license files to confirm all transitive components before signing a public release.

[AndroidX licensing](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt) · [Kotlin license](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) · [SQLCipher license](https://github.com/sqlcipher/sqlcipher-android/blob/master/LICENSE) · [SQLite copyright](https://www.sqlite.org/copyright.html)
