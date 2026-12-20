# Warraq ورّاق — Material You fork of Librera FD

An AI-assisted fork of [foobnix/LibreraReader](https://github.com/foobnix/LibreraReader) (F-Droid flavour),
redesigned in the same spirit as the Download Navi Expressive fork: the foreground UI is rebuilt in
Kotlin + Jetpack Compose / Material 3 Expressive with Material You dynamic colour, AMOLED and custom
seeds, while Librera's reading engines, MuPDF/PDFium, OPDS, sync, scanner and database are kept.

## What changed

### New Compose foreground UI (launcher)
- `com.foobnix.ii.home.LibreraHomeActivity` is now the launcher: bottom pill bar with **Library,
  Recent, Online, Settings**.
- **Library**: Material You grid, Continue-reading hero with progress, search, sort chips
  (Recent/Title/Author/Size/Added), favourite badges, long-press actions, add folder (internal, SD
  card or any cloud DocumentsProvider), folder manager and rescan.
- **Recent**: continue shelf with progress bars, open/remove.
- **Online**: Compose OPDS browser (catalogs from Librera's OPDS list incl. Project Gutenberg,
  Feedbooks, ManyBooks, Unglue.it, etc.) with feed navigation, format buttons and direct download
  into the Library; plus Arabic web libraries (Hindawi, Shamela, Waqfeya, Wikisource, …).
- **Z-Library / custom account libraries**: no site URL or credentials are hardcoded or bypassed.
  The user enters the site URL (and optional login URL, saved username/password kept locally in
  StudioPrefs); “Save & open login” opens an in-app **WebLoginActivity** WebView at that URL with
  refresh / open-external buttons, cookie handling, optional login autofill and a download hook that
  saves PDFs/EPUBs into `Download/Librera` and the Library database, with a capture/no-capture pref.
  Added sources are listed in Online with remove/open actions.
- **Library extras**: uniform fixed-height book cards (title, author, language, progress), long-press
  actions to edit title / author / language (saved to the AppDB) and to assign books to custom
  **book groups** (stored in `app-Groups.json` and filterable as chips; groups can be created,
  renamed and deleted); Arabic books are turned right-to-left automatically from metadata, title,
  author or path, with the language editable per book.
- **Settings**: one unified Material You settings hub (Appearance, Reading Lab, Dictionaries &
  translation, Vocabulary & flashcards, Arabic OCR, Arabic TTS, Online libraries, Cloud library,
  Backup & restore). The old duplicate Preferences links, the added rows inside the classic
  `PrefFragment2` and the old colour/looks/folder duplicates were removed; library folders and
  groups are managed from the Library tab and the remaining classic reading options (status-line
  toggles, volume keys, step, auto-scroll speed, auto RTL) are merged into Reading Lab.
- The old `Studio` tab/dashboard was removed; settings are plain settings pages.

### Material You reader chrome (the classic reader screen)
- The reader's top and bottom bars, drag popups and text-selection sheet now follow the same
  Material You palette as the Compose screens instead of the old theme-colour blocks: neutral
  `surfaceContainer` sheets with rounded inner corners, on-surface icons/labels, primary accents
  for progress/seek, adaptive light/dark system-bar icons, and soft Material cards for popups.
- The persistent recent-books carousel above the footer is off by default (clean reading page);
  it can be re-enabled in Reading Lab.
- **No physical page-curl animation**: the old paper book/calendar curl is removed and saved
  choices are mapped to the clean modern slide transitions (None / Simple horizontal / Simple
  vertical). The Auto-Scroll popup was resized to fit its content, its title clear of the rounded
  corner and the old corner resize wedges hidden.
- The reader gear opens a **small floating Material You quick-settings card** with the main
  settings (Day/Night page, Speech, Sepia-only page palette with RGB background/text sliders,
  contrast, image brightness, typography sliders for reflowable books, PDF/EPUB engine, crop, lock
  zoom, volume keys, remember dictionary) and a fixed **More settings** button for the full page.
  Legacy “All classic options” / “Classic TTS panel” links are gone.
- **Live reader changes**: day/night (reader button and quick card) and page RGB/Sepia changes
  apply immediately in place, without restarting the activity or flashing a white screen, in both
  the paged (PDFium/MuPDF) and scroll viewers. PDF/MuPDF/Comic pages are recoloured with the page
  palette, so Sepia and custom RGB values also affect scanned PDFs (not just reflowed text).
- **Paged reader controls**: the footer tool row is retired. Search, Bookmarks and Contents moved
  up into the pill beside Day/Night and Settings; Annotate, Go to page and Page layout & effects
  now live in the gear's quick-settings card.
- Night-mode selection and TTS-reading highlights use a bright warm `SCREEN` blend on inverted
  pages (instead of a muddy dark overlay) and are based on accurate ink-aligned word boxes.
- Text-selection sheet: **Copy, Look up in dictionary and Translate** are the three matching
  tonal quick-action buttons at the top. The row of bright colour swatches is gone; a bottom mark
  bar has **Underline as the default**, with Highlight, Strikethrough and one **Color** button that
  opens the wheel/hex colour picker. Dictionary lookups default to underline highlighting as well.
  The remaining actions (Bookmark, Share, Find in document, Web Search, dictionary apps) sit
  between the quick actions and the mark bar.
- Removed the LibreraX “try another app” crash/recovery dialog and cross-promotion entries: a
  previously crashed book is simply opened again, and real open failures show a plain message.

### Appearance (Material You)
- System / Light / Dark / AMOLED / E-ink modes, optional pure black (`#000000`) surfaces.
- Wallpaper dynamic colour on Android 12+, or a full Material Color Utilities palette from a seed
  colour with 9 palette styles (Tonal Spot, Vibrant, Expressive, Content, Neutral, Monochrome,
  Rainbow, Fruit Salad, Fidelity) and a contrast slider.
- Applies to the classic views via `TintUtil`/`AppState`. On a fresh install Material You seeds the
  theme once; existing profiles keep their own theme colours (nothing is overwritten on upgrade).
- Reading page colours: **Sepia is the single built-in preset** (old Paper/Grey/Black day presets
  removed) and both day and night background/text can be tuned with RGB sliders; page contrast,
  image brightness, bold scanned text. Changes are applied live in an open reader.
- Lookup/TTS highlight colours (dictionary / translation / TTS), mark style, opacity, auto-highlight.

### Reading Lab (EPUB / PDF, inspired by Book's Story)
- Font family, size, line height, weight, letter spacing, word spacing, first-line indent,
  paragraph spacing, empty lines, alignment, hyphenation, ligatures, image fit/scale, stylesheet
  combination, custom CSS, back-compatible 4-side reflow margins (MuPDF + foliate-js).
- PDF crop margins, **Lock zoom to margins** (pinch-out / zoom-out stops at fit-to-page in paged mode
  and at 1.0× in scroll mode), horizontal/vertical swipe toggles, page-curl/scroll animations,
  RTL default, page numbers.
- **Brightness by edge swipe** (configurable width, optional right edge) using the existing
  `BrightnessHelper` + toast overlay in both reader view stacks.

### Dictionaries, translation, vocabulary & flashcards
- Downloadable offline FreeDict StarDict packs (Arabic↔English first, plus French, Spanish, Italian,
  German, Turkish, Russian, Dutch, Portuguese, Hindi, Indonesian, Chinese, Japanese, Swedish, Polish,
  Greek).
- One lookup dictionary selector and one translation source selector (Google web, MyMemory,
  LibreTranslate server, Wiktionary, or an offline pack); the app auto-picks an installed pack
  matching the selected word's direction.
- Text selection popup adds **Look up in dictionary** and **Translate** besides the original actions;
  `LookupActivity` (Compose dialog) shows results, saves to vocabulary, speaks/copies, and suggests
  nearby words. Direction-aware dictionary choice.
- Looked-up words are highlighted (annotation highlight/underline/strike, separate colours) and saved
  to `app-Vocabulary.json` inside the profile (so backup/sync includes them).
- Vocabulary screen keeps two separate collections: **Dictionary** (words looked up in a dictionary)
  and **Translated** (words translated), with filters (All / Dictionary / Translated / Due now),
  detail dialog; Flashcards screen with spaced repetition (Again 10 min / Hard 1 day / Good / Easy
  ladder) and decks for both collections.

### Arabic OCR on-device (Waraqa) and in-reader text layer
- Port of Waraqa v1 INT8 (ieasybooks/waraqa, Apache-2.0, 14 MB ONNX bundled in `assets/ocr`):
  uneven-paper flattening, percentile stretch, Otsu ink mask, thin-stroke preservation, text bands
  keeping dots/harakat, column splitter, 64 px line recogniser with CTC decoding, bidi visual→logical
  order and paragraph heuristics. Runs on ONNX Runtime Android + OpenCV.
- OCR Studio page: pick PDF or image, page range, resolution, tashkeel toggle, preview, save TXT/EPUB
  (RTL EPUB 3), open/share the EPUB in Librera.
- **Reader text layer**: for scanned PDFs without embedded text, pages are rendered with the bundled
  **PDFium** engine (decodes JBIG2/CCITT scans that Android `PdfRenderer` cannot; Android
  `PdfRenderer` kept only as fallback), then OCR'd lazily and cached per book in `app-OCR/` under
  the profile (cache version `v7-wordboxes`), shared between reader and TTS. Line segmentation uses
  ink bands and the Arabic marginal-notes column is split from the main column; word boxes are
  measured from real ink columns with gap-aware segment merging (word boxes align with printed glyphs
  for selection and highlights). Recognised word boxes are returned as Librera `TextWord[][]`, so
  long-press selection, copy, dictionary, translation, highlights and TTS treat a scanned page like
  a born-digital PDF. Works in paged mode (PDFium/MuPDF) and scroll mode; TTS ensures the page is
  OCR'd before speaking and reads OCR pages line-by-line so audio starts after the first line.

### Arabic TTS (neural, offline, multi-dialect + custom) + TTS memory
- Offline voices via Sherpa-ONNX v2: **Modern Standard Arabic (MSA) Nabra 82M** (Kokoro, 24 kHz,
  ~83 MB), **Levantine / Shami** Kareem (Jordanian, 22 kHz, INT8/FP16), **Gulf / Saudi** Miro,
  Miro v2 and Dii (INT8/FP16), plus Android system TTS. Custom voices can be added from a
  Sherpa-ONNX `.tar.bz2` URL or imported from an unpacked local folder (`.onnx` + `tokens.txt`,
  optional `voices.bin` for Kokoro); custom packs can be removed/deleted.
- Phonemization with piper-phonemize (espeak-ng embedded; its native initializer returns the espeak
  sample rate on success, not 0); both Piper/VITS and Kokoro/Nabra are driven with external phoneme
  codepoints (`GenerationConfig.phonemeCodepoints`), which also avoids the Kokoro “No lexicon”
  failure. Optional **CATT tashkeel** model (abjadai/catt v2 ONNX, downloaded from settings)
  vocalizes plain Arabic before speech for correct MSA case endings/vowels.
- **Auto language detection**: selected/read text is detected as Arabic (script/stopwords) or another
  language; Arabic uses the chosen neural voice, other languages fall back to Android system TTS in
  the detected locale. Can be switched off in the TTS screen.
- Long OCR pages are split into line/sentence chunks (≤180 chars) so synthesis starts quickly and
  playback is progressive; the active line is highlighted as it is read.
- Per-book **TTS memory**: engine, voice, rate, pitch and page/sentence are stored in `AppBook`
  (`app-Progress.json`) and an index shown in the TTS screen; starting TTS again on the same page
  resumes from the saved sentence; pause/stop/page changes save automatically.
- TTS screen lists every pack by dialect with download/use/delete, CATT download, test text with
  detected language, rate/pitch/threads sliders and TTS memory list.

### Cloud library, online libraries, backup
- **Cloud library**: add any Android DocumentsProvider tree (Google Drive, OneDrive, Nextcloud,
  Dropbox, pCloud, SMB provider…) as a library folder (persisted URI permission, scanned by
  Librera's SAF scanner, cached on open via existing cache copy), folder manager + rescan; built-in
  **WebDAV browser** (PROPFIND/GET via existing `WebDavClient`) that opens remote books locally.
- **Backup & restore**: full zip of the profile (settings, progress, bookmarks, annotations, tags,
  vocabulary, Studio prefs snapshot) exported via SAF or quick backup to
  `Download/Librera/Backup`, share, restore (unzip + reload), WebDAV upload + remote backup list &
  restore, optional daily auto-backup.

## Build

Requirements: JDK 21, Android SDK platform 37 (minor 0), build-tools 36. The repo uses the Aliyun
Google/Central mirrors and JitPack (for piper-phonemize); native Librera `.so` files for arm64-v8a and
x86_64 are in `app/src/main/jniLibs` / `app/src/noMupdf/jniLibs` (extracted from the official 10.3.1
APK) and `app/libs/sherpa-onnx-2.0.4.aar` (static-link-ONNXRuntime variant, to avoid duplicate
libonnxruntime.so).

```bash
export JAVA_HOME=/path/to/jdk-21 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleFdroidRelease
```

Release signing uses `RELEASE_STORE_FILE` etc. from `~/.gradle/gradle.properties`; the local keystore
used for the APKs in `dist/` is `../keystore/ii-reader.pkcs12`.

## APKs

- `dist/Warraq-10.3.0-material-you-arm64-release.apk` (real phones, arm64-v8a)
- `dist/Warraq-10.3.0-material-you-x86_64-release.apk` (Waydroid / x86_64 emulators)

The package id remains `com.foobnix.pro.pdf.reader` (replaces Librera FD; uninstall the original or
install over a build with the same key).


## Warraq update (latest)

- **Name & app id**: the app is now **Warraq ورّاق** with application id **`com.warraq.app`**
  (Warraq is a separate installation from the old `com.foobnix.pro.pdf.reader` package).
  Launcher label is `Warraq ورّاق`; the APKs in `dist/` are named `Warraq-10.3.0-...`.
- **Icon & loading screen**: the user-supplied pastel open-book artwork is used as-is for the
  launcher icon (legacy mipmaps + adaptive icon foreground), splash/loading drawable,
  the in-app library loading state, and the book-loading dialog `dialog_loading_book.xml`.
- **Reader chrome / buttons**: top bar has the Material You pill dock with the book cover,
  start-aligned title/chapter and circular tonal buttons (Search, Bookmarks, Contents, Day/Night,
  Settings); the redundant footer tool row is retired, with Go to page/annotate/layout/Read aloud
  moved into the gear settings sheet. The footer is now a page-progress card with a thick gradient
  expressive slider, page pills that open the Go-to-page dialog, and round tonal bottom controls.
- **Headphones button**: single tap starts/pauses read-aloud immediately via `TTSService.playPause`
  (with a cleaner Material headset icon); long-press opens the Speech settings panel.
- **TTS**: default engine is Sherpa-ONNX; Kareem (Levantine) is bundled in `assets/tts` so offline
  Arabic TTS works on first install without download; model/phonemizer are pre-warmed on reader
  open and selection sheet; LocalTts pipelined synthesis (next chunk prepared while current plays).
  Selection no longer auto-opens web dictionaries (old remember-dictionary removed) and the
  Translate quick action shows the in-app lookup dialog with auto AR->EN direction.
- **OCR**: per-page gzipped cache (`v8-perpage`, `ocr/<hash>/<page>.json.gz`, LRU memory pages) and
  a background whole-book OCR scan started as soon as the first scanned page is seen; scan starts
  at the page being read and wraps around the book, so later selection/TTS on any page uses the
  persistent cache without OCR delay. Selection and TTS still share the same quality word boxes.
- **Zoom/rotation/settings**: Lock-zoom-to-margins is on by default and clamps both zoom-out and
  panning to page borders. Screen orientation options include Follow system / Auto rotate /
  Portrait / Landscape. The reader gear sheet starts with General reading, has a collapsed
  Appearance & page colours section (Sepia + Background/Text RGB live preview), and reads text RGB
  sliders. RGB colour changes reload only the visible page image, preserving zoom/page position.

- **Latest icon / TTS / headphone tweaks**: the second user-supplied pastel book image is cropped
  tightly inside the tile corners (zoomed) and used for launcher/adaptive icon, splash, loading
  dialog and library loading state. Bottom headphones button now plays/pauses reading aloud
  directly (`TTSService.playPause`) and uses a Material-style headset vector instead of the old
  glyph; long-press opens Speech settings. Piper/Sherpa-ONNX voices now support multiple
  languages: bundled Kareem Arabic, Nabra MSA, Miro/Dii Gulf, plus downloadable English (US/UK),
  French, Spanish and German Piper voices; auto-language detection selects the installed neural
  voice for the detected language (espeak voice read from each Piper `.onnx.json`), falling back
  to system TTS only when no neural voice is installed for that language.

- **Old TTS removed**: the Android system TextToSpeech selector, system engine settings, system
  pitch slider and fallbacks were removed from the UI/reading path; the app uses only the built-in
  Piper/Sherpa-ONNX neural engine. Both Arabic (Kareem) and US English (Lessac) voices are bundled
  offline; French, Spanish, German and custom voices are downloadable. App id is `com.warraq.app`
  and the icon is the second user image zoomed into the tile so launcher/splash/loading show the
  full pastel book icon without wall margins or cut edges.

- **Vertical (scroll) mode chrome matched to the Material You reader**: the legacy footer
  toolbar row (search / edit / bookmarks / contents) is retired in scroll mode too; Search,
  Bookmarks and Contents moved into the top pill beside Day/Night and Settings, while Annotate,
  Go to page, Page layout, crop and fullscreen live in the gear sheet. The old zoom/pan/contrast
  glyphs are hidden from the scroll-mode top bar. Verified on Waydroid (468x832).


## Latest: real Phonon TTS, voices, home fixes (supersedes earlier Piper/Sherpa notes)

- **Speech engine replaced with Gradium Phonon** (https://github.com/gradium-ai/xn-ptts): the
  old Sherpa-ONNX AAR, piper-phonemize, Kareem/Lessac/Nabra/Miro/Dii voices, CATT tashkeel and
  their UI/downloaders were removed. The app now runs the official `phonon-tts` WebAssembly
  runtime (Phonon inference, 24 kHz mono float PCM) in an off-screen WebView served from a
  private local https origin; audio streams frame-by-frame into a native Android AudioTrack.
- **Models**: Phonon 40m Arabic, German and English checkpoints (CC BY-NC 4.0, gated on Hugging
  Face). The Phonon TTS settings screen stores the user's Hugging Face Read token only in app
  preferences to download the checkpoints; models are loaded from app storage and never bundled
  in the APK. Auto-language detection chooses ar/de/en from the text.
- **Voices**: each installed Phonon model has a Voices dialog to import `.safetensors` voice
  files (from Gradium Studio or the gradium/phonon-voices catalog), select the voice per
  language, and remove imported voices. The selection is passed to Phonon's `addVoice`/`stream`
  API (the default voice is built into the checkpoint).
- **Home**: fresh launch now lands on the Recent tab; the Library title no longer wraps its last
  letter; native AudioTrack playback fixed and verified for Arabic, English and German.

## Latest: reader defaults, zoom lock, selection sheet, quick settings, RTL/OCR and dark letterbox

- **Zoom lock / gestures**: "Lock zoom to margins" is enforced on by default (one-time migration),
  clamps paged-view pinch/fling/button zoom and pan to the page borders, and clamps scroll-mode
  limits so no empty canvas shows around the page while locked. Follow-system orientation is the
  default; edge brightness works on both edges with a 50 dp swipe zone by default.
- **Selection popup**: the text-selection sheet sizes to its content instead of leaving an empty
  band below the underline/highlight/strike/color bar.
- **Quick settings**: switches in the reader quick-settings sheet keep local Compose state so they
  toggle immediately without waiting for a plain Java pref recomposition.
- **Volume keys / RTL**: Volume Down advances to the next page by default regardless of RTL/LTR
  (Volume Up goes back); Arabic script in the file name/title/author, book metadata, opening text
  or OCR cache is detected automatically for RTL page direction.
- **Automatic OCR**: opening a scanned PDF starts the background whole-book OCR scan right away
  (born-digital PDFs with embedded text are skipped) and saves every page to the per-page cache.
- **Dark-mode PDF letterbox**: night pages keep the Sepia page background, while the area around
  the page is now pitch black (`#000000`) in both paged and scroll modes.
