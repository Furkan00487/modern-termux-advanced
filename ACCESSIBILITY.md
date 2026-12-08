# Accessibility

This document defines the accessibility goals, contributor guidelines, supported environments, known limitations, and issue-reporting process for **Modern Termux Advanced**.

## Priorities

The following targets guide engineering work on this project. They describe ongoing design priorities rather than a formal third-party conformance audit:

- **Keyboard and non-touch navigation:** Settings, dialogs, and terminal controls should remain reachable and operable using physical keyboards with predictable focus order and without focus traps.
- **Screen reader semantics:** Interactive Android Views and Jetpack Compose controls should expose clear programmatic labels (`contentDescription`), roles, and state for Android TalkBack.
- **Visual legibility and contrast:** Maintain high-contrast dark interfaces (`ModernTermuxTheme`: `#000000` background, `#F1F5F9` primary text, `#00E5FF` accent) and avoid relying on color alone to convey status.
- **Plain and consistent copy:** Keep UI labels, summaries, and documentation concise and descriptive.

## Contributor Expectations

When modifying user-facing screens, custom views, or documentation:

- **Interactive UI (`:app`, `:terminal-view`, `:x11`):**
  - Provide descriptive `contentDescription` labels on actionable icon buttons and controls; set `contentDescription = null` only on purely decorative icons.
  - Verify focus order and keyboard operability (`Tab`, arrow keys, `Enter`, `Escape`/`Back`) when adding or modifying dialogs, drawers, or settings components.
  - Avoid introducing focus traps inside modal overlays or navigation panels.
  - Spot-check Compose semantics and run `./gradlew test` before submitting a pull request.
- **Documentation:**
  - Maintain sequential heading levels without skipping levels.
  - Use Markdown list syntax rather than manual indentation or symbols, write descriptive link text, and include alternative text for any images.

## Supported Environments and Current Implementation

- **Terminal Screen Reader Support (`TerminalView`):** When an Android accessibility service is enabled (`AccessibilityManager.isEnabled()`), `TerminalView` updates its content description with the current visible terminal text buffer so TalkBack can read session output.
- **Compose Settings and Dialogs:** Preferences, About, and terminal confirmation dialogs are implemented in Jetpack Compose Material 3 (`ModernTermuxTheme`) with labeled interactive components.
- **Input Methods:** Supports Android software keyboards, physical/hardware keyboards, configurable on-screen Extra Keys (`ESC`, `CTRL`, `ALT`, arrow keys, `PGUP`/`PGDN`), and terminal D-pad navigation.
- **Integrated X11 (`:x11`):** Android-side X11 toolbar buttons define `contentDescription` labels for screen readers. Graphical X11 client rendering inside `LorieView` draws pixels directly onto a native surface, so Linux-side assistive software (such as `orca` or desktop scaling/high-contrast themes) must be used inside the Linux environment.

## Known Limitations

- **High-frequency terminal output:** Rapidly redrawing output (build logs, progress indicators, or full-screen curses/TUI programs such as `htop` or `vim`) refreshes terminal cells continuously and can produce verbose screen-reader announcements.
- **X11 application introspection:** Android TalkBack and the Android accessibility hierarchy cannot inspect individual UI widgets rendered by X11 client applications inside `LorieView`.
- **No system AccessibilityService key interceptor:** System-wide `AccessibilityService` key-interception hooks are intentionally omitted from `AndroidManifest.xml` for Google Play Protect compatibility.
- **Right-to-left (RTL) layout:** `android:supportsRtl="false"` is configured in `app/src/main/AndroidManifest.xml`, so RTL layout mirroring is currently disabled.

## Reporting Accessibility Issues

If you encounter missing `contentDescription` labels, unreachable controls, keyboard traps, or contrast issues:

1. Search existing issues to avoid duplicates.
2. Open an [Accessibility Issue](https://github.com/Furkan00487/modern-termux-advanced/issues/new?template=03-accessibility.yml) (or a general [Bug Report](https://github.com/Furkan00487/modern-termux-advanced/issues/new?template=01-bug-report.yml)) with your Android OS version, device model, assistive service or input hardware, and steps to reproduce.

### How Reports Are Handled

- Accessibility reports are treated as technical defect feedback during triage.
- Reporters are never required to disclose medical diagnoses or personal health information.
- Where a practical workaround exists (such as keyboard shortcuts, font adjustment, or Linux-side tools), it will be documented in the issue thread.
- Triage status and resolution progress are communicated directly on the GitHub issue.

## Ownership and Feedback

Accessibility documentation and triage are maintained by the repository maintainers (`Furkan00487`). Suggestions for improving this document or contributor workflows may be submitted via an issue or pull request.
