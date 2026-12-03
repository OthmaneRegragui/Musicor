<p align="center">
  <img src="media/logo.png" alt="Musicor logo" width="128">
</p>

<h1 align="center">Musicor</h1>

<p align="center">
  A dark, minimalist local music player for Android, Linux, Windows, and macOS.
  <br>
  No accounts. No streaming. No telemetry. Just your music.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-blue" alt="License"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.4-blueviolet" alt="Kotlin">
  <img src="https://img.shields.io/badge/Compose%20Multiplatform-1.11.1-informational" alt="Compose Multiplatform">
  <img src="https://img.shields.io/badge/Android-6.0%2B-brightgreen" alt="Android 6.0+">
  <img src="https://img.shields.io/badge/Desktop-Windows%20%7C%20Linux%20%7C%20macOS-lightgrey" alt="Desktop">
</p>

Musicor is a local-first music player built with Kotlin Multiplatform and Compose Multiplatform.
Point it at a folder of MP3s or WAVs and it builds a searchable, playable library - nothing is uploaded anywhere.

## Features

- **Your files, your library** - add any music folder; MP3 and WAV are scanned and indexed locally.
- **Categories** - organize songs into playlists you can name, rename, rescan, and remove.
- **Full playback controls** - play/pause, previous/next, click-to-seek, and loop mode.
- **Cover art** - extracted automatically from tags and shown in lists, the player, and notifications.
- **Edit track info** - fix a title or artist directly in the app.
- **Background playback (Android)** - audio keeps playing with the screen off, backed by a foreground service, wake lock, and proper audio-focus handling.
- **Media controls everywhere** - notification and lock-screen controls on Android, MPRIS2 integration for GNOME/KDE on desktop.
- **Picks up where you stopped** - the current song and position survive app restarts.
- **Self-update** - on startup, checks the GitHub releases of this repo and offers to download the new package in-app (APK on Android, AppImage / deb / EXE / dmg on desktop).
- **Kind to old hardware** - Android 6.0 (API 23) and up, small memory footprint with an 8 MB bounded cover-art cache.

## Platforms

| Platform | Minimum | Status |
|---|---|---|
| Android | 6.0 (API 23) | Full support |
| Linux | Any desktop with a GUI | Full support (AppImage / deb / portable archive) |
| Windows | 10 | Full support (EXE installer) |
| macOS | 11 | Best effort (dmg, not regularly tested) |
| iOS | 15 | In progress (interface only, playback not yet implemented) |

## Downloads

Releases are built automatically by GitHub Actions: every push to `main` produces CI artifacts, and pushing a tag like
`v1.1.1` publishes a [GitHub Release](https://github.com/OthmaneRegragui/Musicor/releases) with all platform packages
attached. To build everything on your own machine, run `./build-all.sh` (only artifacts the host OS supports are
produced; version comes from `packageVersion` in `desktopApp/build.gradle.kts`).

| Version | Android APK | Linux AppImage | Windows EXE |
|---|---|---|---|
| **v1.1.1** | [musicor-1.1.1-android.apk](https://github.com/OthmaneRegragui/Musicor/releases/download/v1.1.1/musicor-1.1.1-android.apk) | [musicor-1.1.1-linux-x86_64.AppImage](https://github.com/OthmaneRegragui/Musicor/releases/download/v1.1.1/musicor-1.1.1-linux-x86_64.AppImage) | [musicor-1.1.1-windows-x64.exe](https://github.com/OthmaneRegragui/Musicor/releases/download/v1.1.1/musicor-1.1.1-windows-x64.exe) |

deb and macOS dmg are attached to the same release.

> **Cutting a release:** bump the version in `androidApp`/`desktopApp` build scripts, then push a tag
> (`git tag v1.1.1 && git push origin v1.1.1`). GitHub Actions builds every platform and attaches the artifacts to a new
> Release automatically - no manual uploads needed.

## Installation

Ready-to-use packages are listed in [Downloads](#downloads) above. Install commands for each format
(you can also build everything yourself, see [Building from source](#building-from-source)):

| Package | Platform | Install |
|---|---|---|
| **APK** | Android | `musicor-android.apk` - enable "Install unknown apps", then open the APK file. The release APK is signed with the bundled release key so in-app updates install over older versions. Set up `keystore.properties` (or CI secrets) to use your own key, see `androidApp/build.gradle.kts`. |
| **AppImage** | Linux | `musicor-linux-amd64.AppImage` - `chmod +x musicor-linux-amd64.AppImage && ./musicor-linux-amd64.AppImage`; single file, no installation (needs FUSE; without it run `./musicor-linux-amd64.AppImage --appimage-extract-and-run`). |
| **tar.gz** | Linux | `musicor-linux-amd64.tar.gz` - portable app image (no FUSE needed): `tar -xzf musicor-linux-amd64.tar.gz && ./com.regtho.musicor/bin/com.regtho.musicor`. |
| **deb** | Linux (Debian/Ubuntu) | `com.regtho.musicor_1.0.0_amd64.deb` - `sudo apt install ./com.regtho.musicor_1.0.0_amd64.deb`; installs a launcher in the app menu. |
| **EXE** | Windows | Build by the Windows CI runner (jpackage needs Windows; it cannot cross-build on Linux) - run the installer, then launch Musicor from the Start menu. |
| **dmg** | macOS | Build by the macOS CI runner - open the dmg and drag Musicor to Applications. |

Notes:

- Desktop packaging picks formats per build OS in `desktopApp/build.gradle.kts`
  (Linux: deb + app image, Windows: EXE, macOS: dmg), so each CI job builds only what its runner supports.
- On Linux, `packageAppImage` produces an app-image *directory* (a bundle with its own JRE); `build-all.sh` and the CI
  workflow convert it into a real single-file AppImage with `appimagetool`, and also archive it as `tar.gz`.
- The Windows build runs fine even though MPRIS is Linux-only: `MprisService` degrades silently when no DBus
  session bus is available.

## Building from source

Requirements:

- JDK 21 (Temurin recommended) - includes `jpackage` for desktop packaging.
- Android SDK (platform 36) for the Android app; set `sdk.dir` in `local.properties` or `ANDROID_HOME` in your shell.
- Xcode only if you work on the iOS app.

| Task | Command |
|---|---|
| Run the desktop app | `./gradlew :desktopApp:run` |
| Desktop with hot reload | `./gradlew :desktopApp:hotRun --auto` |
| Android debug APK | `./gradlew :androidApp:assembleDebug` |
| Android release APK | `./gradlew :androidApp:assembleRelease` |
| Linux packages | `./gradlew :desktopApp:packageDeb :desktopApp:packageAppImage` |
| Windows package | `.\gradlew.bat :desktopApp:packageExe` |
| macOS package | `./gradlew :desktopApp:packageDmg` |
| iOS app | Open `iosApp/` in Xcode and run from there |

Artifacts are written under `androidApp/build/outputs/` and `desktopApp/build/compose/binaries/`.

## Testing

| Suite | Command |
|---|---|
| Desktop / shared logic | `./gradlew :shared:jvmTest` |
| Android host tests | `./gradlew :shared:testAndroidHostTest` |
| iOS simulator tests | `./gradlew :shared:iosSimulatorArm64Test` (macOS only) |

## Tech stack

- **Kotlin Multiplatform** - shared logic and UI across Android, desktop, and iOS.
- **Compose Multiplatform + Material 3** - one UI codebase, dark theme throughout.
- **AndroidX Media** - MediaSession, audio focus, and the playback foreground service.
- **mp3agic / mp3spi** - tag extraction and MP3 decoding on the JVM.
- **dbus-java** - MPRIS2 media controls on Linux.
- **Gradle with version catalogs + GitHub Actions** - build automation for APK, Linux AppImage/tar.gz/deb, and EXE.

## Project structure

```
musicor/
├── androidApp/          # Android application (entry point + manifest)
├── desktopApp/          # Desktop JVM application (window, MPRIS)
├── iosApp/              # iOS application (Xcode project)
├── shared/              # Shared Kotlin Multiplatform module
│   ├── commonMain/      #   Platform-independent UI and logic
│   ├── androidMain/     #   Playback service, SAF folder scanning
│   ├── jvmMain/         #   Desktop playback, MPRIS helpers
│   ├── iosMain/         #   iOS entry point
│   ├── androidHostTest/ #   Android host tests
│   ├── commonTest/      #   Shared tests
│   ├── jvmTest/         #   Desktop tests
│   └── iosTest/         #   iOS tests
├── gradle/              # Version catalog and wrapper
└── media/               # Brand assets (logo)
```

## License

This project is licensed under the Apache License, Version 2.0. See the [LICENSE](./LICENSE) file for the full text.