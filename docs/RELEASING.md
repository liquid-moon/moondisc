# Making a release

Android only installs an update over an app signed with the same key. Make the key once, before the first public release, and keep two copies of it somewhere safe. If it is lost, everyone has to uninstall and start again.

1. In Android Studio: Build, Generate Signed App Bundle or APK, APK, Create new. Save the file outside this folder.
2. Create `keystore.properties` next to `settings.gradle.kts`. Git ignores it.

   ```
   storeFile=/path/to/moondisc.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
3. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and add the changes to `CHANGELOG.md`.
4. Run `./gradlew assembleRelease`. The APK is in `app/build/outputs/apk/release`.
5. On GitHub, make a release with a tag such as `v0.16.0`, and attach the APK and a zip of `kodi/context.moondisc`.
