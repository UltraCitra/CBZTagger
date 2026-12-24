<p align="center">
  <img src=".github/assets/app-icon.svg" width="88" height="88" alt="CBZTagger app icon" />
</p>

<h1 align="center">CBZTagger</h1>

<p align="center">
  <strong>English</strong> | <a href="README.ko.md">한국어</a>
</p>

**CBZTagger** is an offline Android app for editing **CBZ comic metadata (`ComicInfo.xml`)** and managing **ZIP compression**.

> [!NOTE]
> **Backing up original `.cbz` files** is recommended before batch editing, recompressing, or renaming large collections.

---

## Download

Download the latest APK from [GitHub Releases](https://github.com/UltraCitra/CBZTagger/releases/latest).

- **Requires**: Android 8.0 or higher
- **Free Storage**: At least 2× the size of the CBZ file being edited

---

## Screenshots

| Library | Library (E-Ink) | Editor | Editor (E-Ink) |
| :---: | :---: | :---: | :---: |
| <img src=".github/assets/screenshot-library-light.jpg" width="190" alt="Library" /> | <img src=".github/assets/screenshot-library-eink.jpg" width="190" alt="Library (E-Ink)" /> | <img src=".github/assets/screenshot-editor-light.jpg" width="190" alt="Editor" /> | <img src=".github/assets/screenshot-editor-eink.jpg" width="190" alt="Editor (E-Ink)" /> |

<sub>Sample comic shown in screenshots: <a href="https://www.peppercarrot.com/">Pepper&amp;Carrot</a> by David Revoy (CC BY 4.0).</sub>

---

## Key Features

### 1. Offline & Local-Only
- Works **completely offline** on local storage without internet permission.
- Opens folders, subfolders, and individual `.cbz` files directly while preserving existing tag data without loss.

### 2. Metadata Editing & Page Management
- Edit series, issue/volume numbers, authors, summary, and other core comic metadata.
- **Auto-extract metadata** from English and Korean filenames, and fill series-based titles in one tap.
- Assign cover, story, double-page, and other **page types** individually or across page ranges, and manage **bookmarks** via bulk editor or preview long-press.
- **Reorder pages, add or remove image files**, and organize chapter filename prefixes directly inside `.cbz` archives without recompressing existing images.

### 3. Series Management
- Browse your library grouped by **series and unassigned books**, and move books into new or existing series.
- Supports **bulk series metadata editing**, **issue number ordering**, and **series batch renaming**.

### 4. ZIP Compression & Batch Tools
- Updates `ComicInfo.xml` and page structures quickly **without recompressing existing images** by default; optional settings allow **recompressing on save** or **compressing newly added images only**.
- Automatically optimizes image compression so files do not grow larger.
- Supports **Batch Compress**, **Batch Edit Tags**, **Batch Extract from Filenames**, **Batch Rename**, and **Batch Delete**, with safe mid-batch cancellation and failure summaries.

### 5. Import External Image Folders
- Packs external image folders and nested subfolders into a **single `.cbz` archive** while preserving folder structure.
- Supports keeping original filenames, sequential renumbering, and removing source folders after import.

### 6. E-Ink Mode & Library Cache
- Dedicated **E-Ink Mode** with high-contrast Light/Dark themes and an animation-free, flicker-free UI across screens and dialogs.
- Replaces scrolling with **page-by-page navigation** supporting swipe, direct page jump, and hardware volume, page, and directional keys (including inside dialogs).
- **Library Cache** speeds up startup and automatically reuses cached metadata and cover thumbnails even when `.cbz` files are moved between folders.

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
Built and documented in collaboration with generative AI.
