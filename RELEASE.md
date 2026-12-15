# Release checklist

State of 2026-11-29: version 1.0.1 (versionCode 2), minSdk 32 (Android 12), targetSdk 37.

Release candidate checked 2026-11-23 (everything except signing): `assembleRelease` builds (unsigned without
`keystore.properties`, 29.6 MB APK), baseline profile regenerated, 114 unit + 6 device tests green, release code (qa)
monkey seeds 601–610 without crash or ANR, cold start on the emulator about 0.83–1.08 s (landscape; portrait not timed).
Glide 5.0.9 → 5.0.10. What is left before uploading: the signing key, the privacy policy URL and the store forms below. Planned channels: Google
Play, own website (APK), F-Droid. No crash reporting, no analytics, no ads: the app collects no personal data.

## Before every release

- [ ] `versionCode` +1 (every upload needs a higher one) and `versionName` in `app/build.gradle`;
      `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` with the changes.
- [ ] Outside code: `python3 tools/updates/check.py --new` shows the libraries, and the code and data copied into the
      project, that have a newer version. Update them, then their entry in `tools/updates/copied.json`.
- [ ] Full check passes: `SEEDS="<two new numbers>" zsh tools/check/check.sh` (see `tools/check/README.md`).
- [ ] Baseline profile regenerated after bigger changes: `./gradlew :app:generateBaselineProfile` (see
      `baselineprofile/README.md`).
- [ ] Tests: `./gradlew :app:testDebugUnitTest`, `./gradlew :app:connectedUitestAndroidTest` (emulator), stability run
      on the release code: `./gradlew :app:assembleQa` + `tools/monkey/qa_run.py`.
- [ ] Signed build: copy `keystore.properties.example` to `keystore.properties` (git-ignored) and fill it in, then
      `./gradlew :app:bundleRelease` (Google Play, AAB) and / or `./gradlew :app:assembleRelease` (APK).
- [ ] Back up `release-mappings/` (git-ignored) with the signed files: every release build keeps its R8 mapping there
      by itself (`app/release-mapping.gradle`, gzipped, named by version, code, time and map id), so a clean can't
      lose it. Release builds shorten class and method names, and a crash report pasted by a user is readable only
      with the mapping of that exact build (gunzip it, then `retrace` in the Android SDK). Google Play also gets it
      inside the AAB. F-Droid builds produce their own mapping, so their crash reports stay shortened.

## Once, before the first release

- [x] Legal texts `app/src/main/assets/notice/privacy_en.txt` and `tos_en.txt` rewritten 2026-11-21 (OPUM-Labs,
      Switzerland, Swiss law; shown in every app language). Still advisable: a check by someone with legal knowledge.
- [ ] Put the privacy policy online (Google Play needs a public URL), e.g. on opum.ch.
- [ ] Signing key: create one keystore and keep it (and its passwords) safe and backed up. An app can only be updated
      with the same key, and users can switch between channels only if the APKs are signed with the same key. On
      Google Play, Play App Signing holds the key that signs what Play delivers: to keep one signature for Play and the
      website, upload your own app signing key to Play instead of letting Google generate one.
- [ ] Translations (added 2026-11-21 by Claude for 17 languages): a native-speaker look, at least at the longer hints.

## Google Play

- [ ] App content, Data safety: data collected: none; data shared: none (the app sends nothing to us; connections to
      the sites you open, search, filter lists, Google News / Translate on request are your browsing, not collection
      by the app).
- [ ] Permission declarations:
  - `QUERY_ALL_PACKAGES`: core function web browser (open links in the app that handles them, list font apps).
  - `REQUEST_INSTALL_PACKAGES`: web browser that downloads files, including APKs the user chooses to install.
  - Foreground service type `dataSync` (download manager; on Android 14+ a user-initiated transfer job instead):
    short video of a download running.
- [ ] Content rating questionnaire (a browser: unrestricted internet access).
- [ ] Store listing from `fastlane/metadata/android/en-US/` (title, short and full description); screenshots and
      feature graphic still to make.

## Own website

- [ ] Publish the signed APK together with its SHA-256 certificate fingerprint
      (`apksigner verify --print-certs app-release.apk`).
- [ ] The app has no update check of its own: tell users where to find new versions (or add a check later).

## F-Droid (signed by F-Droid)

F-Droid builds the app itself from the public source and signs it with its own key (decided 2026-11-29, like
Thunderbird and others): an F-Droid install and a GitHub / Google Play install cannot update each other; switching
means uninstalling (backup first). GitHub and Google Play use our key (own app signing key in Play App Signing).
A reproducible build was tried: everything matched except `libopumadblock.so`, which comes out different on F-Droid's
Linux server than on macOS.

What F-Droid needs, in place:
- GPL-3.0 license, no prebuilt code without source, no Google Play services. F-Droid's scanner stops the build at any
  `.jar` file in the source, so libraries come from Maven or as source in the app (Material Color Utilities).
- No dependency info block in the APK (`dependenciesInfo` in `app/build.gradle`): F-Droid does not accept it.
- `libopumadblock.so` is rebuilt from source in the recipe (`native/adblock-jni/build.sh android`, fixed Rust, NDK
  and cargo-ndk versions). Rebuild the checked-in libraries with the script after changing the Rust code.
- Release builds on Java 21 (`gradle/gradle-daemon-jvm.properties`, guard in `app/build.gradle`); the recipe installs
  Java 21 and a C compiler (Rust's build scripts need one).

Every release: tag the commit `v<versionName>` in the public repository (F-Droid finds new tags itself:
`UpdateCheckMode: Tags`) and attach the signed `opum_browser-v<versionName>.apk` to the GitHub release. The recipe's
`commit` is the full hash of the tagged commit, not the tag.

Recipe for the F-Droid merge request (`metadata/ch.opumlabs.opumbrowser.yml` in fdroiddata), in the field order and line breaks
that F-Droid's format check (`fdroid rewritemeta`) wants; the file must end with a newline:

```yaml
AntiFeatures:
  NonFreeNet:
    en-US: Google Translate, Google Lens, Google News and video download helpers,
      only when you use them.
Categories:
  - Browser
License: GPL-3.0-or-later
AuthorName: OPUM-Labs
AuthorEmail: app@opum.ch
SourceCode: https://github.com/OPUM-LABS/OPUM-Browser
IssueTracker: https://github.com/OPUM-LABS/OPUM-Browser/issues

AutoName: OPUM Browser

RepoType: git
Repo: https://github.com/OPUM-LABS/OPUM-Browser.git

Builds:
  - versionName: 1.0.1
    versionCode: 2
    commit: 16c6934e30e4b664d9a4c902e82b8f4b507b215a
    subdir: app
    sudo:
      - echo "deb https://deb.debian.org/debian trixie main" > /etc/apt/sources.list.d/trixie.list
      - apt-get update
      - apt-get install -y -t trixie openjdk-21-jdk-headless
      - apt-get install -y gcc libc-dev
      - update-alternatives --auto java
    gradle:
      - yes
    srclibs:
      - rustup@1.28.2
    rm:
      - app/src/main/jniLibs/arm64-v8a/libopumadblock.so
      - app/src/main/jniLibs/armeabi-v7a/libopumadblock.so
      - app/src/main/jniLibs/x86/libopumadblock.so
      - app/src/main/jniLibs/x86_64/libopumadblock.so
    build:
      - $$rustup$$/rustup-init.sh -y --profile minimal --default-toolchain 1.100.0
        --target aarch64-linux-android --target armv7-linux-androideabi --target x86_64-linux-android
        --target i686-linux-android
      - source $HOME/.cargo/env
      - cargo install --locked cargo-ndk@4.1.2
      - export ANDROID_NDK_HOME=$$NDK$$
      - ../native/adblock-jni/build.sh android
    ndk: r29

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: 1.0.1
CurrentVersionCode: 2
```

The store texts in `fastlane/metadata/` are already in the format F-Droid reads.
