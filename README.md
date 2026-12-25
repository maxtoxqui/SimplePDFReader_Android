# Simple Reader

**Simple Reader is a 100% Free & Open Source (GNU GPLv3), offline-first PDF, Markdown, and document reader & studio Android app, part of the Simple Open suite.**

- **Package ID:** `com.simpleopen.reader`
- **License:** GNU GPLv3 ([LICENSE](LICENSE))
- **Minimum Android Version:** Android 10 (API 29) · Target SDK 35
- **Privacy & FOSS:** Zero proprietary services, zero Google Play Services, zero Firebase, zero ads, zero trackers, zero network permissions — F-Droid ready

## Features (v0.1.0)

- **Document Library:** Local-first recents, pinned documents, title search, PDF/Markdown filtering, list & grid views, and local JSON backup & restore.
- **PDF & Markdown Reader:** Smooth continuous scroll and book pager modes, crisp multi-tier zoom with horizontal drift lock and optional stretch zoom, PDF Reflow text mode, password-protected PDF unlocking, full-document search, and quick Markdown editing.
- **Annotations & Index:** Five-color word-snap and freehand marker highlights, page flags, standalone and highlight-attached comments, embedded chapter table of contents, and exporting annotated PDF copies.
- **Offline Document Tools:** Merge PDFs, visually organize/rotate/delete/extract/split PDF pages, and convert offline between PDF and PNG/JPG images, Word (`.docx`), Markdown (`.md`), and plain text (`.txt`).
- **Simple Open Experience:** Material 3 design with System, Light, Dark, and AMOLED Black themes (plus optional Android 12+ dynamic color) and per-app English / Español language switching.

## Building from Source

### Prerequisites

- **JDK 21** (Java/Kotlin bytecode targets 17)
- **Android SDK Platform 35** and **Build-Tools 35.0.0**

### Commands

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Run Android lint checks
./gradlew lintDebug

# Build the debug APK
./gradlew assembleDebug
```

## License

Copyright (C) 2026 Simple Open Contributors

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. See [LICENSE](LICENSE) for the full text.
