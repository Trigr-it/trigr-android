# Trigr Android — Project Context

> Handoff document for future Claude Code sessions working on this repo.

## Purpose

Trigr Android is the companion app to the **Trigr** desktop app (Windows, Tauri/Rust). It reads the same `keyforge-config.json` text-expansion config and uses the Android **Accessibility Service** to expand trigger keywords system-wide.

When the user types a trigger word followed by a space (e.g. `nodeaddy `) inside *any* text field on the device, Trigr replaces it with the full expansion text from the imported config.

The app is offline-only, has no backend, no auth, no telemetry, no cloud sync. The desktop config file is selected manually via the Android file picker; no automatic file watching across devices.

## Tech stack

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3
- **Min SDK:** 26 (Android 8.0)
- **Target / Compile SDK:** 35
- **Build:** Gradle 8.6, AGP 8.2.2, Kotlin 1.9.22
- **Architecture:** MVVM — `MainActivity` (Compose UI) + `MainViewModel` + `TextExpansionService` (AccessibilityService) + `ConfigParser`
- **Key dependencies:** Compose BOM 2024.02.00, Gson 2.10.1, androidx.lifecycle 2.7.0, core-ktx 1.12.0, activity-compose 1.8.2

## Repo

- GitHub: https://github.com/Trigr-it/trigr-android (public)
- Working directory on dev machine: `E:\Development\trigr-android`
- The Tauri/Rust desktop repo lives at `E:\Development\Trigr-Tauri` and is **completely separate** — do not touch it from this project.

## Config file schema

The config file is `keyforge-config.json`, written by the desktop app. Text expansions are top-level keys of this shape:

```json
"GLOBAL::EXPANSION::nodeaddy": {
  "data": {
    "category": "Admin",
    "displayName": "Node - Address",
    "html": "...",
    "text": "1 Example Street, Townsville",
    "triggerMode": "space"
  },
  "label": "Node - Address",
  "type": "expansion"
}
```

Parsing rules — implemented in `ConfigParser.kt`:

1. Iterate **all** top-level keys of the JSON object.
2. Include a key if and only if:
   - it starts with `GLOBAL::EXPANSION::`, **and**
   - its `type` field equals `"expansion"`.
3. The **trigger keyword** is the substring after the final `::` (e.g. `GLOBAL::EXPANSION::nodeaddy` → `nodeaddy`).
4. Use `data.text` as the expansion. **Ignore `data.html` entirely.**
5. Use `data.displayName` as the display name.
6. Use `data.category` as the category. If null/missing, fall back to `"General"`.
7. The config file may also contain profiles, settings, macros, or other entries — silently skip everything that is not a `type == "expansion"` entry.
8. Trigger matching is **case-sensitive**.
9. `triggerMode` is always `"space"` for the MVP — the trigger fires when the user types `<trigger><space>`.
10. **Never modify `keyforge-config.json`** — Trigr Android is read-only.

## File layout

```
trigr-android/
├── settings.gradle.kts
├── build.gradle.kts                   # root, AGP + Kotlin plugin versions
├── gradle.properties
├── gradle/wrapper/
│   ├── gradle-wrapper.jar
│   └── gradle-wrapper.properties      # Gradle 8.6
├── ANDROID_CONTEXT.md                 # this file
└── app/
    ├── build.gradle.kts               # applicationId, sdk versions, deps
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml        # declares MainActivity + accessibility service
        ├── kotlin/com/trigr/android/
        │   ├── MainActivity.kt        # Compose UI
        │   ├── MainViewModel.kt       # state, import logic, prefs
        │   ├── ConfigParser.kt        # JSON → ExpansionEntry list
        │   ├── TextExpansionService.kt# AccessibilityService implementation
        │   └── ui/theme/
        │       ├── Color.kt           # all brand color tokens
        │       ├── Theme.kt           # TrigRTheme composable
        │       └── Type.kt            # Roboto + monospace style
        └── res/
            ├── values/
            │   ├── colors.xml         # only XML colors used (status bar)
            │   ├── strings.xml
            │   └── themes.xml         # initial system bars
            └── xml/
                └── accessibility_service_config.xml
```

## Branding tokens — DO NOT hardcode hex anywhere else

| Token                | Value      |
| -------------------- | ---------- |
| Primary              | `#7C5CFC`  |
| PrimaryVariant       | `#5B3FD4`  |
| Background dark      | `#12121F`  |
| Surface dark         | `#1A1A2E`  |
| Background light     | `#FFFFFF`  |
| Surface light        | `#F5F5FF`  |
| OnPrimary            | `#FFFFFF`  |
| OnSurface dark       | `#E8E8F0`  |
| OnSurface light      | `#1A1A2E`  |
| Success              | `#4CAF50`  |
| Warning              | `#FFC107`  |
| Error                | `#F44336`  |
| Chip background      | Primary @ 15% alpha |

Defined in `Color.kt`. Use them via `MaterialTheme.colorScheme.*` or via the named constants. The default theme is **dark**.

## Key implementation notes

- **Accessibility service is the heart of the app.** Without it enabled, expansions don't fire. The UI has a status card prompting the user to enable it via `Settings.ACTION_ACCESSIBILITY_SETTINGS`.
- **Expansion algorithm** in `TextExpansionService.onAccessibilityEvent`:
  1. Filter to `TYPE_VIEW_TEXT_CHANGED` only.
  2. Debounce: ignore events within 80ms of the previous one (prevents replacement loops).
  3. Read the current text from the source `AccessibilityNodeInfo`.
  4. If it ends with `<trigger> ` (any loaded trigger + a single space), build a replacement: prefix + expansion + space.
  5. Apply via `ACTION_SET_TEXT`, then move the cursor to the end via `ACTION_SET_SELECTION`.
  6. Recycle the source node.
- **Self-event filter:** the service tracks `lastReplacementText` and ignores the immediate echo of its own `ACTION_SET_TEXT`, in addition to the 80ms debounce.
- **Persistence:** the URI of the most recently imported config is stored in `SharedPreferences` (`trigr_prefs`). On launch, `MainViewModel.tryAutoReload` re-reads it silently using the previously granted persistable URI permission.
- **No internet permission**, no network code anywhere.
- **No background work** beyond the accessibility service itself.

## Known MVP limitations

- The config file must be re-imported via the picker on a fresh install (no cross-device sync).
- Persistable URI permissions can be revoked by the OS or user; if so, "Re-sync" will fail and the user must re-import.
- Only `triggerMode == "space"` is implemented. Other trigger modes (e.g. instant, on punctuation) are out of scope.
- Triggers are matched **case-sensitively**.
- `data.html` (rich text) is ignored — only the plain `data.text` is expanded.
- Some apps with custom IME/editing pipelines may not support `ACTION_SET_TEXT` cleanly. Stock fields (Gboard, EditText, most chat apps) work; some games and webviews may not.
- No undo for an expansion once performed.

## Build / install

```bash
# from E:\Development\trigr-android
./gradlew assembleDebug
# APK lands at: app/build/outputs/apk/debug/app-debug.apk

# install to a connected device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

After install, the user must:

1. Open Trigr.
2. Tap **Import Config** → pick `keyforge-config.json` from storage.
3. Tap **Open Accessibility Settings** → find **Trigr** in the list → enable.
4. Type a trigger followed by a space in any text field to test.

## Constraints — do not violate

- No hardcoded colours in Compose code (use tokens / `MaterialTheme.colorScheme`).
- No internet permission, no networking, no backend, no telemetry.
- Do not modify `keyforge-config.json` — read only.
- Do not touch `E:\Development\Trigr-Tauri` from this project.
- `data.html` must be ignored — always use `data.text`.
- Triggers match case-sensitively.
