# Warraq ورّاق

**Warraq** is a Material You e-book reader for Android, based on **Librera Reader**.
It keeps Librera's reading engines and formats while adding a cleaner Material You interface, offline neural text-to-speech, on-device OCR for scanned PDFs, offline dictionaries and Arabic reading support.

- **Package:** `com.warraq.app`
- **License:** GPL-3.0

## Download

Get the latest build from the [Releases page](https://github.com/ADH787/warraq/releases/latest).

| File | Device |
| --- | --- |
| `Warraq-10.3.0-material-you-arm64-release.apk` | Most Android phones (arm64-v8a) |
| `Warraq-10.3.0-material-you-x86_64-release.apk` | x86_64 emulators and Waydroid |
| `Warraq-10.3.0-material-you-arm64-release.zip` | Compressed copy of the arm64 APK for sharing |

## Features

- **Material You reader UI** — redesigned library, reader bars and settings with dynamic colour support.
- **Paged and vertical scroll modes** — clean page layout, expressive progress bar, quick access to search, bookmarks, contents and settings.
- **Offline neural TTS** — Gradium Phonon text-to-speech for Arabic, German and English, plus an optional Android/Google system TTS engine. Phonon voices can be imported from `.safetensors` files.
- **Document OCR** — on-device OCR turns scanned PDF pages into selectable and speakable text. Opening a scanned PDF starts a background full-book scan and caches each page.
- **Offline dictionaries** — downloadable monolingual StarDict dictionaries for several languages, plus translation and external dictionary app support.
- **Arabic reading** — automatic right-to-left detection for Arabic books, Arabic UI support and Arabic OCR/TTS.
- **Reading controls** — Sepia day/night page colours with live RGB tuning, contrast and brightness, lock-zoom-to-margins, follow-system orientation, volume-key page turning and dark-mode letterboxing.
- **Library** — All books is the default view, with title/author/size/date sorting, folder browsing and full-storage scanning.

## Phonon TTS models

The Phonon model files are **not bundled** in the APK. They are gated on Hugging Face under CC BY-NC 4.0:

- [gradium/phonon-40m-ar](https://huggingface.co/gradium/phonon-40m-ar)
- [gradium/phonon-40m-de](https://huggingface.co/gradium/phonon-40m-de)
- [gradium/phonon-40m-en](https://huggingface.co/gradium/phonon-40m-en)

Accept the model terms on Hugging Face, then paste your own Hugging Face **Read** token in **Speech settings** to download the models. The token is stored only on the device and is never embedded in the app or this repository.

## Build

Requirements: JDK 21 and the Android SDK.

```bash
./gradlew :app:assembleFdroidRelease
```

Release signing uses the `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` properties from `~/.gradle/gradle.properties`.

## Credits

Warraq is a fork of **[Librera Reader](https://github.com/foobnix/LibreraReader)** by Ivan Ivanenko (foobnix) and the Librera contributors. All credit for the original reader, its reading engines and its foundation belongs to Librera and its contributors.

Warraq is distributed under the GNU General Public License v3. See [LICENSE.txt](LICENSE.txt).
