<div align="center">

# Hedera ❦

**Reference and annotate Markdown documents on the go. Offline and private.**

**Install:** not in any store yet; see [Build & run](#build--run) for now.

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84.svg?logo=android&logoColor=white)](#build--run)

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01-read-dark.png" alt="Hedera showing a Markdown note in Read mode: headings, emphasis, a link and a numbered list" width="320">

</div>

---

## What & why

Technical documents live in Markdown: specs, READMEs, runbooks, notes, answers you saved from an LLM. Hedera is for reaching one quickly when you are away from your desk, reading it comfortably, and leaving notes on it as you go.

- **Reference.** Open a file or a whole folder of notes in two taps. Jump through it by its headings, search it, follow links between notes, and tap a link or task box straight from the page.
- **Annotate.** Select any passage and write a note on it. Annotations stay in the app until you save or share them as a Markdown file, ready to take back to your desk.
- **Edit when you need to.** Hybrid mode lets you type into the styled page with every Markdown symbol in place; Edit mode shows the plain source with line numbers.
- **Private.** Hedera has no internet permission, so it cannot connect to anything. No accounts, ads, analytics or tracking. Your files never leave the phone.

Hedera is a fork of [PilcrowMD](https://github.com/pilcrowmd/pilcrow), built on its careful native rendering.

**Looking for a Mac app?** PilcrowMD has one in beta: [pilcrowmd.com/mac](https://pilcrowmd.com/mac). A Mac version of Hedera is not planned.

## Tablets

PilcrowMD 1.1.7 makes room for a tablet screen:

- **Files beside the note.** In landscape, the file panel stays next to the open note, so you can
  pick the next file without closing the one you are reading.
- **Files button in portrait.** In portrait, the note uses the full width, and a toolbar button
  shows the file panel.
- **Reading width.** Settings > Reading width offers Narrow, Medium and Wide (Medium is the
  default). The text column keeps its width when you change Reading text size, so a smaller size
  fits more words on a line. Phones are unchanged.

<div align="center">

<table>
  <tr>
    <td align="center" width="50%"><img src="docs/screenshots/tablet-two-pane-dark.png" width="400" alt="Tablet in landscape: the file panel beside the open note"><br><sub>Landscape: the file panel beside the open note</sub></td>
    <td align="center" width="50%"><img src="docs/screenshots/tablet-reading-width-wide.png" width="400" alt="The same note with Reading width set to Wide"><br><sub>The same note with Reading width set to Wide</sub></td>
  </tr>
  <tr>
    <td align="center" colspan="2"><img src="docs/screenshots/tablet-portrait-files-open.png" width="300" alt="Tablet in portrait with the file panel open"><br><sub>Portrait: the file panel opened from the toolbar</sub></td>
  </tr>
</table>

</div>

## Features

- **Three ways to view a file.** Read for a polished page, Hybrid for editing the styled text, Edit for the source.
- **Annotations.** Select text, tap Annotate, write a note. Every annotated document is listed on the start screen; save or share each one as Markdown.
- **Full GitHub-Flavored Markdown.** Headings, emphasis, lists, task lists, quotes, tables, footnotes, callouts, front matter, pictures stored with the note.
- **Code** with syntax highlighting and a one-tap copy button.
- **Math** with LaTeX, inline and display, chemistry included; `\(…\)` and `\[…\]` work too.
- **Mermaid diagrams**, drawn on the phone, offline.
- **Tappable links**, including addresses written out in the text (`https://…`, `www.…`, e-mail, `tel:`, `geo:`, `obsidian://` and more).
- **Tick task boxes** with a tap, in Read and Hybrid.
- **Favorites and Recent.** Star a file from the reader or any row; swipe left or right between the lists.
- **Vaults.** Add a folder of notes and browse it; links between notes open the other note, Back returns.
- **Search** with highlighted matches, and a **Contents** panel built from the headings.
- **Reading comfort.** Four reading fonts and three code fonts, or your own font file; separate text sizes for reading and editing; first-line indents as in a book; full-screen reading.
- **Themes.** Dark, true-black AMOLED and warm-cream Light, or follow the phone.
- **Export to PDF**, paginated and print-styled, with normal or narrow margins.
- **Statistics**: words, characters, paragraphs, lines and reading time.
- **Safe saving.** A save never leaves a half-written file, and unsaved edits survive a crash.
- **Nine languages.** English, Polish, German, French, Spanish, Italian, Ukrainian, Hindi and Chinese (Simplified).

## Screenshots

<div align="center">

<table>
  <tr>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01-read-dark.png" width="190" alt="Read mode"><br><sub>Read</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02-hybrid-dark.png" width="190" alt="The same note in Hybrid mode, Markdown symbols visible"><br><sub>Hybrid: the same note, editable</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03-math-amoled.png" width="190" alt="LaTeX math and a table in the AMOLED theme"><br><sub>Math and tables, AMOLED</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04-diagrams-light-uk.png" width="190" alt="Mermaid diagrams in Ukrainian, Light theme"><br><sub>Mermaid diagrams, Light</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05-code-dark.png" width="190" alt="Syntax-highlighted code blocks"><br><sub>Code</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06-edit-pl.png" width="190" alt="Edit mode with line numbers, in Polish"><br><sub>Edit, with line numbers</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/07-home-dark.png" width="190" alt="Start screen: recent files, with tabs for Annotations, Favorites, Recent and Vaults"><br><sub>Start screen</sub></td>
    <td align="center" width="25%"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/08-settings-dark.png" width="190" alt="Settings: language, theme, accent hue, fonts"><br><sub>Settings</sub></td>
  </tr>
</table>

</div>

## How it is made

Markdown is drawn as native Android text, not as a web page, which keeps it fast, exact and safe. The one exception is Mermaid: drawing a diagram needs a browser engine, so a hidden, locked-down WebView turns each diagram into a picture, with no network, no file access and no way into the app. Details: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [SECURITY.md](SECURITY.md).

## Build & run

Needs JDK 21 and the Android SDK (API 36). The phone needs Android 8.0 or later.

```bash
git clone https://github.com/MadameMinty/pilcrow.git
cd pilcrow
./gradlew installDebug    # builds and installs on a connected phone
```

The build downloads the Mermaid library once, so it needs a network connection. The debug build installs next to any other copy of Hedera, as "Hedera debug".

## Feedback

Bug reports and ideas are welcome: [open an issue](../../issues/new/choose). Code contributions are not accepted for now; see [CONTRIBUTING.md](CONTRIBUTING.md). Report security issues privately, as [SECURITY.md](SECURITY.md) explains.

If Hedera is useful to you, you can [leave a tip on Ko-fi](https://ko-fi.com/mmeminty).

## License

Hedera is free software under the **GNU General Public License v3.0 or later**, with an additional permission for two EPL-2.0 libraries ([LICENSE-EXCEPTION](LICENSE-EXCEPTION)). It comes with no warranty; see [LICENSE](LICENSE).

Copyright © 2026 pleree (PilcrowMD). Hedera's changes copyright © 2026 Minty.

Third-party libraries, fonts and their licences: [LICENSES.md](LICENSES.md), and in the app under Settings, About, Open source licenses.

## Acknowledgements

- [PilcrowMD](https://github.com/pilcrowmd/pilcrow) by pleree, which Hedera is built on.
- [Markwon](https://github.com/noties/Markwon), [Prism4j](https://github.com/noties/Prism4j), [Sora Editor](https://github.com/Rosemoe/sora-editor), [JLatexMath](https://github.com/opencollab/jlatexmath) and [Mermaid](https://mermaid.js.org/).
- Fonts under the SIL Open Font License: Source Serif 4, Merriweather, Atkinson Hyperlegible Next, JetBrains Mono, IBM Plex Mono, Iosevka, and Noto Sans Symbols 2 for the ❦ mark.
