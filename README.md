# Cuenta tu historia

An offline Android video journal in Spanish, built with Kotlin and Jetpack Compose. Android 10+; compile and target SDK 35. It bundles 120 questions with permanent numeric IDs. No account, server, analytics, ads, upload service, or internet permission.

The app stays in portrait. Read a question, tap **Grabar**, then **Detener**. During capture, a tall camera preview stays visible beside a recording indicator and elapsed timer. Long questions scroll independently so the stop control stays within reach, including with large system text. Each take creates a separate MP4 in `Movies/Cuenta tu historia/`. Navigation saves the current question immediately, including unanswered questions. **Ajustes** contains playback, manual sharing, and physical backup instructions.

## Build and test

Install JDK 17 and Android SDK 35. Set `ANDROID_HOME` or a local, untracked `local.properties` file.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs build, unit tests, lint, and API 35 emulator tests, and uploads a test APK. Instrumentation fixtures are generated color patterns and a synthetic 440 Hz tone; they contain no personal media. Tests remove only their own disposable answers. See [verification](docs/VERIFICATION.md) for observed results and checks still requiring a physical phone.

## Recovery and storage

Capture uses the front camera, a visible preview, H.264 (target 720p / 1.8 Mbps), and mono AAC (96 kbps). A compatible size, frame rate, and bitrate are selected from device capabilities. Android MediaRecorder's `setNextOutputFile` switches private MP4 parts without restarting the camera or audio encoder. The rollover threshold is **8 MiB**, approximately 35 seconds at the target combined bitrate, and longer for scenes that compress below that bitrate. There is no app duration limit. The screen stays awake during capture.

The recording UUID, original question, take number, and creation time are committed to SQLite before capture starts. Finalized parts are flushed on rollover. Home, locking, leaving the app, camera errors, microphone silencing, and normal stop attempt to finalize capture. Process death and force-stop cannot run cleanup: the next launch attempts recovery of the contiguous, finalized prefix. A truncated last part is discarded; a never-finalized first part may mean no footage can be saved. Sudden power loss also depends on filesystem and device write durability; this is not a guarantee of zero loss.

Parts are remuxed without re-encoding into a single pending MediaStore row, using a common timestamp shift per part anchored on continuous AAC samples, clamped to increasing video timestamps, to retain each part's A/V offset and its orientation. The merger rejects incompatible tracks or orientations. It scans both tracks for readable samples, checks plausible duration, and decodes frames near both ends. A durable verified receipt is written before publishing; the public URI is checked again before marking the answer saved and removing private parts. Failed work remains private for retry on launch/foreground or from Ajustes. The UUID filename and persisted URI make crash retries repeatable. Saved answers are never republished after a user deletes their public file.

Filenames include question, take, timestamp **in UTC** (stable when the phone's timezone changes), and a full random UUID. Local take numbers never decrease after a deletion. Saved videos use one permanent copy; recovery needs temporary additional space. The storage budget reserves the captured bytes again for publication, 64 MiB of safety space, and two rollover parts. It warns at about 20 remaining minutes and stops near the reserve. Estimates use the configured combined bitrate and account for both temporary and published copies; actual duration varies.

A copied album is the primary backup. Open the copy and verify image and sound before removing the phone copy via Gallery or Files. Manual sharing grants temporary read permission to the same MediaStore MP4. The selected app controls its destination or upload; opening the share sheet does not prove a backup succeeded.

Clearing data or reinstalling resets the question flow. Already published shared videos remain in the album, but the new installation does not automatically import its former private index. Use Gallery/Files for those videos. Private unfinished recovery parts are removed on uninstall: recover them first.

## Release signing and updates

The downloadable debug APK is for testing. Its debug signing key stays outside this repository. Do not rely on the default debug key as your long-term release identity. Before distributing a lasting installation, the owner should create and securely back up an owner-controlled release keystore **outside this checkout**, for example:

```sh
keytool -genkeypair -keystore /secure/offline/location/story-release.jks \
  -alias story-release -keyalg RSA -keysize 3072 -validity 10000
./gradlew assembleRelease
zipalign -p 4 app/build/outputs/apk/release/app-release-unsigned.apk /tmp/story-aligned.apk
apksigner sign --ks /secure/offline/location/story-release.jks \
  --ks-key-alias story-release --out /tmp/cuenta-tu-historia-release.apk /tmp/story-aligned.apk
apksigner verify --verbose /tmp/cuenta-tu-historia-release.apk
```

Use SDK build-tools versions of `zipalign` and `apksigner`. Enter passwords at their interactive prompts; never put them in git, shell arguments, or build logs. Keep the application ID `org.cuentatuhistoria`, use the **same release key**, and increase `versionCode` for every in-place update. A release key cannot update a debug-signed installation directly. Back up and verify its published videos before replacing that installation. Losing the release key can prevent future in-place updates.

## Privacy

No media leaves the app automatically. Camera and microphone permissions are requested only when recording is requested. No broad storage permission is requested. Android itself and a manually chosen sharing application have their own behavior. The repository contains only generic source, documentation, and synthetic test media.
