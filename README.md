# Lite Home

Lite Home is a small Android TV home-screen replacement. It intentionally contains no cloud-drive,
WebDAV, media-library, or playback functionality.

## Features

- TV and regular Android launcher-app discovery, with paged D-pad navigation.
- Five configurable home shortcuts. Press Menu or long-press OK on a shortcut to edit it.
- Clock, weather city selection, wallpaper gallery, and one optional boot application.
- Android 6.0 (API 23) through Android TV API 34 support.

## Build

Use the checked-in Gradle Wrapper:

```powershell
.\gradlew.bat clean test lint assembleRelease
```

The Gradle release APK is unsigned. Sign release artifacts with the existing Lite Home production
keystore outside the source tree so credentials are never committed.

## Release

Current version: **2.5** (`versionCode 16`). See `RELEASE_NOTES_2.5.md`.
