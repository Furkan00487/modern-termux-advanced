# Contributing to Modern Termux Advanced

Please review these project guidelines before opening an issue or pull request.

> **Repository scope:** `Furkan00487/modern-termux` is archived and read-only. Active development takes place in [`modern-termux-advanced`](https://github.com/Furkan00487/modern-termux-advanced) (phone/tablet with integrated X11) and [`modern-termux-tv`](https://github.com/Furkan00487/modern-termux-tv) (Android TV).

## Module Layout

- `:app` — Main Android application, Jetpack Compose Material 3 Expressive UI, bootstrap installer, and lifecycle management.
- `:x11` — Integrated Termux:X11 display server bundled in the same APK (`arm64-v8a`), including native C/C++ submodules (`xserver`, `libx11`, etc.) and patches under `x11/src/main/cpp/patches/`.
- `:terminal-emulator` — Core VT terminal emulation engine.
- `:terminal-view` — Android terminal rendering and input handling.
- `:termux-shared` — Shared Termux constants, utilities, and shell/result infrastructure.

## Local Setup and Testing

Native X11 components are tracked as Git submodules. Clone the repository with:

```bash
git clone --recurse-submodules https://github.com/Furkan00487/modern-termux-advanced.git
cd modern-termux-advanced
```

If you cloned without `--recurse-submodules`, initialize submodules afterwards:

```bash
git submodule update --init --recursive
```

Run the unit test suite (matching the GitHub Actions `Unit tests` workflow):

```bash
./gradlew test
```

Local release builds (`./gradlew downloadBootstraps assembleRelease`) are unsigned unless signing environment secrets are configured. Official signed APKs are built exclusively in GitHub Actions.

## Pull Request Guidelines

1. **Keep changes focused:** Submit one logical change per pull request. Avoid unrelated formatting edits, drive-by refactoring, or unsolicited modifications to CI workflows and Gradle dependencies.
2. **Preserve project customizations:** When porting commits or fixes from `termux/termux-app` or `termux/termux-x11`, preserve Modern Termux modifications (single-APK `:x11` architecture, event-driven activity lifecycle without polling watchdogs, GPU/hardware acceleration hooks, and the AMOLED Material 3 theme).
3. **Leave version bumps to releases:** Incrementing `versionCode` in `app/build.gradle.kts` triggers bootstrap and MOTD updates in `TermuxInstaller`. Do not modify `versionCode` or `versionName` in regular feature or bugfix PRs unless coordinated with a maintainer.
4. **Commit conventions:** Use [Conventional Commits](https://www.conventionalcommits.org) prefixes (`feat:`, `fix:`, `refactor:`, `docs:`, `ci:`). Append `[skip ci]` to documentation-only commits.
5. **Verifiable submissions only:** Report only tests and device checks you actually executed. Low-effort automated pull requests with unverified descriptions or broad unrelated diffs will be closed without review.

## Issues and Support

- Search existing issues before opening a new report.
- Use the [Bug Report](https://github.com/Furkan00487/modern-termux-advanced/issues/new?template=01-bug-report.yml) or [Feature Request](https://github.com/Furkan00487/modern-termux-advanced/issues/new?template=02-feature-request.yml) template and fill in all required device details.
- For package runtime issues inside `$PREFIX`, report upstream at [termux/termux-packages](https://github.com/termux/termux-packages).

## Licensing and Attribution

This project is licensed under **GPL-3.0-only** ([`LICENSE`](LICENSE)), while `:terminal-emulator` and `:terminal-view` retain Apache-2.0 upstream notices. When porting upstream or third-party code, document origin and modifications in [`NOTICE`](NOTICE) (and [`x11/NOTICE`](x11/NOTICE) for X11 changes).

## Code of Conduct and Accessibility

Participation is governed by [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md). User-facing UI and documentation changes must follow [`ACCESSIBILITY.md`](ACCESSIBILITY.md).

## Security

Do **not** open public issues or pull requests for security vulnerabilities. Follow [`SECURITY.md`](SECURITY.md).
