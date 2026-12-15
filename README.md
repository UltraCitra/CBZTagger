<p align="center">
  <img src=".github/assets/app-icon.svg" width="88" height="88" alt="CBZTagger app icon" />
</p>

<h1 align="center">CBZTagger</h1>

<p align="center">
  <strong>English</strong> | <a href="README.ko.md">한국어</a>
</p>

**CBZTagger** is an offline Android app for editing **CBZ comic metadata (`ComicInfo.xml`)** and managing **ZIP compression**.

> [!NOTE]
> **AI-Assisted Development Notice**  
> This project was built and documented in collaboration with generative AI.  
> Backing up original `.cbz` files is recommended before batch editing, recompressing, or renaming large collections.

---

## Download

Download the latest APK from [GitHub Releases](https://github.com/UltraCitra/CBZTagger/releases/latest).

- **Requires**: Android 8.0 or higher
- **Free Storage**: At least 2× the size of the CBZ file being edited

---

## Key Features

### 1. Offline & Local-Only
- Works completely offline on local storage with no `INTERNET` permission.
- Opens folders, subfolders, and individual `.cbz` files while preserving any custom XML tags already present.

### 2. Metadata Editing & Page Management
- Edit series, issue and volume numbers, title, publisher, release date, genre, reading direction, summary, notes, and author credits.
- Auto-extract metadata from English and Korean filenames, and fill series-based titles in one tap.
- Assign cover, story, double-page, and other page types individually or in batches with range selection.
- Add, edit, or bulk-manage page bookmarks.

### 3. ZIP Compression & Batch Tools
- **Keep Original** updates `ComicInfo.xml` quickly without recompressing images, and **Compress** supports levels 0–9.
- Incompressible image formats are compressed only when smaller, with a setting to skip them.
- Supports **Batch Compress**, **Batch Edit Tags**, **Batch Parse Filenames**, **Batch Rename**, and **Batch Delete** in the library.

### 4. Import External Image Folders
- Packs external image folders and nested subfolders into a single `.cbz` archive while preserving the internal folder structure.
- Keeps original filenames in natural order by default, with optional sequential renumbering and optional deletion of source folders after import.
- Automatically places `ComicInfo.xml` at the CBZ root. If multiple exist across subfolders, the most recently modified one is promoted to root and the rest are preserved as `.bak`.

### 5. E-Ink Mode & Library Cache
- Dedicated **E-Ink Mode** with high-contrast Light/Dark themes and a minimal, flicker-free UI.
- Replaces scrolling with page-by-page navigation supporting swipe, direct page jump, volume keys, page keys, and directional keys.
- **Library Cache** speeds up startup loading, with on/off control, cache size inspection, and one-tap clearing in Settings.

---

<details>
<summary><strong>Building from Source &amp; Tech Stack</strong></summary>

### Prerequisites
- **JDK 17**, **Android SDK** (`compileSdk = 35`, `minSdk = 26`), **Gradle 8.11.1** (`./gradlew`)

### Commands
```bash
./gradlew testDebugUnitTest   # Run unit tests
./gradlew assembleDebug       # Build Debug APK
./gradlew assembleRelease     # Build Release APK
```

> For signed release builds, create `keystore.properties` in the project root (ignored by `.gitignore`):
> ```properties
> storeFile=your-release-key.jks
> storePassword=YOUR_STORE_PASSWORD
> keyAlias=YOUR_KEY_ALIAS
> keyPassword=YOUR_KEY_PASSWORD
> ```

### Tech Stack
- Kotlin · Jetpack Compose (Material 3) · AndroidX (Lifecycle, ViewModel, Activity Compose, DocumentFile) · Kotlin Coroutines · JUnit 4

</details>

---

## License

This project is licensed under the **MIT License**. See [LICENSE](./LICENSE) for details.
