# Security Policy

## Supported versions

Only the latest version of Hedera receives security fixes. Please update before reporting an issue if you can.

## Reporting a vulnerability

**Please do not open a public issue for a security vulnerability.** Report it privately through GitHub: the repository's **Security** tab, **Report a vulnerability** ([direct link](../../security/advisories/new)). Include as much as you can:

- the Hedera version (Settings, About),
- the device model and Android version,
- steps to reproduce, with a sample Markdown file if relevant,
- what an attacker could do with it.

Reports are acknowledged as soon as possible, with updates while the issue is looked into.

## Security posture

Hedera is a local, offline reader and editor. Its design removes whole classes of risk:

- **No internet permission.** The app does not hold Android's `INTERNET` permission, so Android itself refuses any connection from it. Nothing you open leaves the phone.
- **Native Markdown rendering.** Markdown is drawn as native Android text, not as HTML in a browser. The one exception is a hidden, sandboxed WebView that only turns Mermaid diagrams into pictures (below).
- **Scoped file access.** Files are opened and saved through Android's Storage Access Framework, with access you grant file by file or folder by folder. Hedera does not ask for broad storage access.
- **No accounts, analytics, ads or telemetry.** No analytics or crash-reporting libraries are bundled, and nothing phones home.
- **Offline reading.** Reading makes no network requests. Web pictures are never fetched; pictures stored with the note are read from the device only.
- **Your annotations and fonts stay in the app.** Annotations are kept in the app's private storage, never written into your documents, until you save or share them. A font file you choose is copied into the app's private storage and used for drawing only.
- **Content integrity.** Saves are atomic: a failed save never leaves a partial or corrupted file. Content is kept byte for byte (line endings and front matter are not rewritten).

### The one WebView: Mermaid diagrams

Mermaid diagrams are drawn on the phone, offline, by the official Mermaid library (MIT licence) bundled in the app. It runs in a hidden WebView that is never shown or attached to a window, and only turns the diagram text into a picture. What it cannot do:

- **No network.** Network loads are blocked, every request other than the drawing page and its bundled script (both served from inside the app) is refused, and the app has no `INTERNET` permission.
- **No file or content access.** No `content://` addresses, no other documents, no app storage.
- **No JavaScript bridge.** The page cannot call any app code; the app only reads back the finished picture.
- **No navigation and no pop-up windows.**
- **Strict mode.** Mermaid runs in its "strict" security mode (labels sanitised, click handlers off).

Each diagram has an 8-second time limit. A diagram that is broken, unsupported or too slow is shown as its source; the app never crashes on a diagram. The build downloads the exact Mermaid package and refuses it unless its SHA-256 matches a pinned value. Details: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#mermaid-diagrams-the-one-webview).

## Out of scope

Generally outside the threat model, though you are still welcome to report them:

- issues that need a rooted or already compromised device, or physical access to an unlocked one;
- social engineering that tricks someone into opening untrusted files or granting access;
- known vulnerabilities in dependencies with no realistic way to exploit them through Hedera (please still report them, so they can be updated);
- slowness or memory use with pathologically large files.

## Disclosure

Coordinated disclosure: report privately, the issue is fixed, a fixed version is released, then an advisory is published crediting you (unless you prefer not to be named). Please keep it private until the fix is out.
