## Summary

<!-- Describe what changed and why. Reference the related issue (e.g., Fixes #123) if applicable. -->

## Scope

<!-- Check all affected modules or areas. -->

- [ ] `:app` (Android UI, Settings, Lifecycle, Installer)
- [ ] `:x11` (Integrated X11 Java/JNI/native server or `x11/src/main/cpp/patches/`)
- [ ] `:terminal-emulator`
- [ ] `:terminal-view`
- [ ] `:termux-shared`
- [ ] CI / Docs / Resources

## Verification

<!-- State only checks you actually ran and observed. -->

- [ ] `./gradlew test` passed (or awaiting GitHub Actions `Unit tests`)
- [ ] Tested on device / emulator (Android version and ABI: `...`)
- [ ] Not run locally (reason: `...`)

## Checklist

- [ ] Changes are scoped strictly to this task with no unrelated refactors, dependency changes, or CI workflow edits.
- [ ] Existing Modern Termux customizations remain intact (single-APK `:x11` integration, event-driven lifecycle without polling watchdogs, GPU/hardware acceleration support, Material 3 AMOLED theme).
- [ ] Upstream attribution and license notices (`NOTICE`, `x11/NOTICE`, `GPL-3.0-only`) are updated if external code is ported.
