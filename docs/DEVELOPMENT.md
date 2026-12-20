# Development

MyTV Live is a native Android app in Kotlin with Jetpack Compose (foundation only: no Material and no TV library, to
keep the APK small and the screens fast on older TVs) and AndroidX Media3 for playing. How it is put together:
[ARCHITECTURE.md](ARCHITECTURE.md).

- **Application id and package:** `com.tinteractive.mytvlive`.
- **SDK levels:** minSdk 26 (Android 8.0), targetSdk 36, compileSdk 37.
- **Developed and tested on:** a Philips 2021/22 UHD Android TV (Android 11, 1920×1080).

## Layout of the repository

| Path | What |
|---|---|
| `android/app` | The app: code in `src/main`, unit tests in `src/test` |
| `tools/strings.py` | All texts in every language; writes the `strings.xml` files |
| `tools/check_subtitles.py` | Checks that every setting's explanation fits on one line |
| `tools/aapt2_checksums.py` | Adds the `aapt2` checksums of all three operating systems to the dependency verification |
| `tools/tv.sh` | Build, install, launch, screenshot and key helper for a TV on your network (reads `.env`) |
| `tools/release.py`, `tools/releases.json` | Publishing a release and its notes; maintainer only |
| `docs/` | This file, architecture, installing, privacy, features and credits |
| `AGENTS.md` | Instructions for AI coding agents that install MyTV Live or work on the code |
| `.github/` | CI workflow, Dependabot and its checksums workflow, issue forms, pull request template |

## Build and check

You need JDK 17 or newer and the Android SDK (platform 37). Put the SDK path in `android/local.properties`
(`sdk.dir=…`) or set `ANDROID_HOME`. The Gradle wrapper and plugin versions are pinned in the project.

```
cd android
./gradlew :app:assembleDebug          # debug build; no signing key needed
./gradlew :app:assembleRelease        # release build (R8); unsigned without a key

# what CI runs on every pull request
./gradlew :app:testDebugUnitTest :app:lintRelease :app:detekt :app:assembleRelease
```

- **Tests** are JVM unit tests (no device): reading playlists and guides, merging channels, countries, the viewer's
  order, catch-up addresses, the wizard's steps, the updater's checks. Add one for new logic that can be tested without
  a device.
- **Lint** fails on errors; deliberate exceptions are in `android/app/lint.xml`, each with its reason.
- **detekt** fails on new findings (`android/app/detekt.yml`).
- **Dependency verification:** every library and plugin Gradle downloads must match its SHA-256 in
  `android/gradle/verification-metadata.xml`. After changing a version, write the checksums again with an empty Gradle
  home and review the diff:
  ```
  GRADLE_USER_HOME=<empty folder> ./gradlew --write-verification-metadata sha256 :app:testDebugUnitTest :app:lintRelease :app:detekt :app:assembleRelease
  python ../tools/aapt2_checksums.py
  ```
  Gradle only writes what your own computer downloads; the script adds the `aapt2` checksums of the other operating
  systems. In a Dependabot pull request the workflow *Dependabot checksums* does both and adds a commit. GitHub holds
  CI for that commit until a maintainer approves it on the pull request (*Approve workflows to run*): review the
  checksums, approve, and merge once CI is green. If Dependabot no longer rebases the pull request because of that
  commit, comment `@dependabot recreate`.

## Texts

Every text the viewer sees is in the table in `tools/strings.py` (English, Dutch, German, French) and in one file per
other language in `tools/strings/` (Spanish, Italian, Portuguese); every language has every text. Change it there and
run `python tools/strings.py`, which writes the `strings.xml` files; commit both. A setting's explanation must fit on
one line on a 1080p TV: `python tools/check_subtitles.py`.

## Running on a TV

Copy `.env.example` to `.env` (never committed) and fill in the TV's address. Then:

```
tools/tv.sh connect      # adb connect to the TV
tools/tv.sh build        # release build (waits while another Gradle build runs)
tools/tv.sh install      # install it on the TV
tools/tv.sh launch
tools/tv.sh shot out.png # a screenshot
tools/tv.sh key KEYCODE_DPAD_LEFT
tools/tv.sh log
```

To try the app without a subscription, choose **Demo** in the welcome screen: made-up channels with a made-up guide,
all playing one open-licence film (`data/Demo.kt`). Never put a real provider address, user name or password in an issue, a test or a commit.

## Signing and releases

Without a key the release APK is unsigned (fine for CI and forks). A fork that wants its own updates signs with its own
key (`private/keys/signing.properties` or the `MTL_*` variables in `.env.example`) and sets `mtl.updateRepo` to its own
repository. Only the maintainer publishes releases of MyTV Live itself: raise `appVersion` in
`android/app/build.gradle.kts`, add the version at the top of `tools/releases.json` and `CHANGELOG.md`, build, and run
`python tools/release.py --publish`.
