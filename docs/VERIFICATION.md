# Verification report

This report distinguishes automated checks, emulator observations, and checks still requiring a physical phone. Only generated camera scenes and synthetic media were used. No personal recordings are included in this repository.

## Portrait redesign — 2026-12-10

Version 1.0.1 keeps the activity locked to portrait and redesigns welcome, questions, and capture. The camera preview fills the available vertical space with proportional center cropping. TextureView already compensates sensor orientation, so the app no longer rotates that image a second time. The timer starts when MediaRecorder actually starts, resets for each take, and continues past an hour.

- Final `assembleDebug` and `lintDebug`: pass. No test changes are included; existing test files are unchanged.
- API 35 visual checks: normal and 200% text, upright synthetic front-camera preview, stop and successful save, another take with timer reset, and Home → reopen returning to a stopped question screen. Updated screenshots contain only the emulator's generated camera scene. Physical-phone camera and speech checks below remain outstanding.

### Welcome screen follow-up

The welcome screen now shows a short introduction, a preview of the saved question (or question 1 for a new journal), and a pinned start/continue action. Build and lint pass; no tests were added or changed. API 35 manual checks confirmed that Continue opens the displayed question and that the welcome content scrolls at 200% text while its action remains visible. The welcome screenshot is updated.

## Initial release verification — 2026-12-09

The following observations describe version 1.0. Current redesign results are recorded above.

### Build and automated checks

- `assembleDebug`, `testDebugUnitTest`, `lintDebug`, and `assembleDebugAndroidTest`: pass. Five JVM tests cover all 120 IDs and endpoints, filename uniqueness and timezone stability, storage reserve rules, and audio-first seam timing.
- API 29 (Android 10) and API 35 (Android 15) emulators: all 10 instrumentation tests pass on the final source on each version, including an AAC seam regression that rejects added audio gaps.
- API 36 (Android 16) AOSP emulator: all 10 instrumentation tests pass before the final preview clipping and publication-confirmation hardening. Final changes are covered by the API 29 and API 35 runs.
- Instrumentation covers persistent unanswered navigation, finishing/resuming question 120, monotonic take numbers, three-part single-file publication, corrupt-tail recovery under the original question, no valid first part, active-recording exclusion, crash-after-insert reuse, crash-after-publication reuse, Gallery-style deletion without republishing, and retained parts after a failed join followed by a successful retry.
- MP4 tests use H.264 color patterns and an AAC 440 Hz tone. They check both tracks, duration, decodable beginning/end frames, one public answer, and repeatable recovery. They do not prove acoustic speech quality on a physical microphone.
- Android lint passes with no errors. Remaining warnings include the intentionally requested SDK 35 target, portrait orientation, available dependency updates, and optional Kotlin convenience APIs. They are not hidden by a baseline.
- APK manifest inspected: camera, microphone, and AndroidX's internal receiver permission only. No internet or broad storage permission. Debug certificate has the generic Android Debug identity.

## Emulator scenarios

The app was installed and opened in airplane mode on a clean AOSP emulator. The welcome screen rendered with the supplied Spanish copy. After reinstall, navigation to unanswered question 3 followed by force-stop and cold relaunch reopened question 3 directly. Screenshots in [screenshots](screenshots/) are real emulator captures.

- Camera/microphone denial followed by retry: Spanish explanation and working retry observed.
- Three separate takes under question 1, with a visit to question 2 and back before the third: preserved. Normal Detener, Home, and screen lock all finalized and saved video.
- One 263.68-second emulated front-camera take crossed three native 8 MiB rollovers. Exactly one public MP4 appeared, and private parts were removed after verification. The copied file decoded end to end, with 7,764 H.264 frames and 11,349 AAC samples and strictly increasing source timestamps. This run exposed 30–43 ms of extra join padding; the final merger uses a common audio-anchored shift with monotonic video timestamps. A new automated audio-boundary regression passes on Android 10 and 15. Perceptual speech continuity remains a real-phone check because emulator audio was synthetic/silent.
- 200% system font size: question, preview, and pinned Detener remain visible and readable. A live preview clipping problem was found and fixed, then visually rechecked.
- At about 90 MiB free, the app refused to start safely and showed a Spanish explanation.
- With free space reduced to about 1 MiB during capture, it stopped, attempted publication, displayed pending-save feedback, and retained the private MP4. After deleting the disposable filler file, Ajustes → Reintentar guardado saved the answer. Two more retries left exactly one public file for its UUID and no private parts.
- Force-stop after two finalized rollover parts: reopening recovered one 179-second video under the original UUID/question, with partial-recovery feedback. On this emulator the active final part was also playable. Both measured AAC boundaries were 23.22 ms (one sample interval), with strictly increasing video/audio timestamps and successful full decoding. The finalized parts were about 85–87 seconds each on this compressible scene; an unfinalized part of that length can still be lost on another device or on actual power loss. Eight MiB is a byte threshold, not a fixed time guarantee.
- Camera and microphone sensor privacy toggles on Android 15 each ended capture and saved a video. Recents/task removal was exercised; Android's live Recents can leave an Activity resumed, so the final app also finishes on loss of window focus, with pause/stop backstops. Reopening showed Grabar and the saved recording.
- In-app playback, the Gallery album, and Gallery video playback were observed. Manual sharing opened the generic Android sheet with the same published filename. No usable external backup destination was available in airplane mode, so no completed shared copy is claimed.
- A physical host-side copy was made with adb pull and decoded with FFmpeg. This checks a copied file, not an actual USB cable or SD-card workflow.

- Deleting the disposable recovered take in Gallery removed its public row. Ajustes showed the Spanish missing-video message; the other four videos and question position remained intact.
- Uninstall on a disposable Android 15 installation left all five published test videos byte-for-byte identical (SHA-256 checked before and after). Reinstall opened the welcome screen with Empezar con la pregunta 1 and a fresh private journal.
- GitHub Actions build and Android 15 emulator jobs pass. The first run exposed an obsolete SDK installer default; the workflow now requests supported platform-tools explicitly.

## Physical-phone checks still required

- Audible speech quality, camera compatibility, and perceptual audio continuity across rollover on representative Android 10–15 phones, including long multi-hour sessions and the largest vendor-supported font size.
- Competing camera/audio applications, incoming calls, microphone revocation, and manufacturer-specific task removal, lock, battery, or thermal behavior.
- Abrupt power loss on disposable hardware. Force-stop tests cannot establish filesystem durability after actual power removal.
- Physical cable, SD-card, and USB-drive backup, opening the copied video on the destination, and a chosen sharing application's completed backup. A share sheet is not a backup receipt.
- Owner-key release installation followed by a signed in-place update, retaining the same key/application ID and increasing the version code.

## Privacy review

The actual staged files, all 120 question texts, synthetic media metadata, screenshot contents, and local git author configuration were inspected. The staged diff's public-visibility redaction scan reported no findings. Source paths, local SDK configuration, keys, APKs, build reports with host metadata, recovery files, and test recordings are excluded. Commit identity uses generic project contributors; no personal brief was copied into the repository.
