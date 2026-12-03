# readyin'

An Android app for **speed-reading ebooks, one word at a time**. Each word is flashed
at a fixed spot with its central letter picked out in colour, so your eyes never have
to move. You set the speed, and the app handles the pauses a book needs: chapter
titles, section headings, scene breaks and pictures.

| Library | Reading | Chapter pause | Picture | Resume countdown | Sidebar |
|---|---|---|---|---|---|
| ![](docs/library.png) | ![](docs/reader.png) | ![](docs/chapter.png) | ![](docs/image.png) | ![](docs/countdown.png) | ![](docs/sidebar.png) |

## Reading

- **Adjustable speed**, 100 to 1000 words/min in steps of 25, changeable while reading
  (slider or − / +).
- **Play / pause** by tapping anywhere on the reading area or the big button.
- **Pivot letter** of every word in colour, locked to the centre of the screen between
  two guide rules (as in the reference video). Pick one colour, or several: they then
  cycle in the order you picked them.
- **Automatic pauses**
  - chapter titles: a full-screen card, 4 s by default;
  - sub-section titles: a shorter card, 2 s;
  - scene breaks (`* * *`, `<hr>`): 1 s;
  - **images**: the picture is shown full screen and reading waits for a tap
    (or continues after 3, 5, 10 or 20 s, your choice).
  Stacked headings ("Chapter 3" + "The Storm") are merged into a single card.
- **After a pause you triggered**, reading restarts at the **beginning of the sentence**
  you were in, after a **3 s countdown** (0 to 6 s in the settings) that shows the
  sentence it is going back to. The first words after a restart come in a little slower.
- **Natural rhythm** (adjustable): longer on commas, full stops, long words and
  paragraph ends, so fast reading stays comprehensible. Set it to 0 for a metronome.
- Previous / next **sentence** and **chapter** buttons, and a seek bar.
- Your place is saved automatically; leaving the app pauses it.

## Page view

The book icon in the top bar switches to a normal book layout: swipe through the pages,
with chapter titles, paragraphs and pictures. The **sentence being read is highlighted**
(the current word in bold) and the page follows the reading. Tap any sentence to jump to
it; if you swipe away, a button brings you back to the current sentence.

![](docs/pageview.png)

## Sidebar: where exactly am I?

The sidebar button (top bar) pauses and opens a panel with the page (real page numbers
for PDFs, 250-word pages otherwise), progress bar and percentage, chapter *n* of *N*,
words read, **time left at the current speed**, the **text around you** with the current
word highlighted, **bookmarks**, and the **full list of chapters** (tap to jump, current
one highlighted). On tablets and in landscape it docks beside the text.

## Library and files

- The app reads books from **a folder you choose** (system folder picker, remembered,
  sub-folders included) and from its own `Books` folder, where files you add are copied.
  You can also *Open with readyin'* from any file manager.
- Formats: **EPUB** (2 and 3, table of contents, covers, SVG covers), **PDF** (text,
  outline chapters, embedded pictures), **TXT**, **Markdown**, **HTML**, **FB2**
  (and `.fb2.zip`), **DOCX**, **ODT** and **RTF**.
- Covers and titles come from the EPUB metadata; other books get a typographic cover.
- Long-press a book to reset its progress (or delete a copied file).

## Settings

Themes (System, Paper, Light, Night, Black), font (serif, sans, mono) and word size,
guide lines, pivot colours, rhythm, countdown, pause lengths, image behaviour,
screen-on and full-screen reading, sentence preview while paused. English and French.

## Not supported / limits

- **MOBI / AZW / KFX** and DRM-protected files cannot be read.
- **Scanned PDFs** have no text to read; the app says so instead of showing nothing.
- PDFs carry no paragraph or heading information, so paragraphs and chapters come from
  spacing heuristics and the PDF outline; the position of a picture inside a PDF page is
  approximated (pictures are placed after the page's text).
- Pivot letters and timing are tuned for space-separated scripts (Latin, Cyrillic, Greek...).

## Project layout

```
readyin/src/main/kotlin/app/readyin/
  model/    Block, Token, ReadingPlan, Tokenizer, Normalizer      (pure Kotlin)
  parse/    EPUB, TXT, Markdown, HTML, FB2, DOCX, ODT, RTF         (JSoup, no Android)
  reader/   ReaderController: the playback state machine           (coroutines)
  data/     Library (folders, progress, bookmarks), PdfParser, Settings
  ui/       Compose: library, reader, word canvas, sidebar, settings
```

The reading engine and the parsers have no Android dependency, so they are unit-tested
on the JVM with virtual time (countdown, sentence restart, image holds, speed changes).
Screens are rendered with Robolectric and written to `readyin/build/screenshots`.

```
./gradlew :readyin:testDebugUnitTest     # tests + screenshots
./gradlew :readyin:assembleDebug         # APK in readyin/build/outputs/apk/debug
```

Requires the Android SDK with platform 37 (`compileSdk 37`, `minSdk 26`).
