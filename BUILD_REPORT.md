# Build Report — Smart Player V1.0 (project: allplay-player)

Fresh project, built from zero on 2026-12-10. Nothing was copied from any
earlier project: sources, resources, wrapper and verification artifacts were
all created/generated for this project alone (verify dir
`~/workspace/allplay-verify-v1/`, R generated from this project's own
resources).

## Identity

- App name / label: **Smart Player** (renamed from the working name AllPlay at the user's order, 2026-12-10; package unchanged), package `com.allplay.player`
- Kotlin 2.0.20, Java 17, compileSdk/targetSdk 34, minSdk 24
- versionName `1.0`, versionCode `1`
- Engine: **Media3 ExoPlayer 1.4.1** (`media3-exoplayer`, `media3-ui`,
  `media3-session` — version verified live on Google Maven; POMs + AARs
  fetched fresh into the verify dir)
- `DefaultRenderersFactory` with `EXTENSION_RENDERER_MODE_PREFER` +
  decoder fallback, so software/extension decoders are preferred where a
  platform decoder is missing (helps MKV/FLV-style files as far as Media3
  itself supports them). **No FFmpeg is bundled** (size) — see limits.

## Architecture

| File | Role |
|---|---|
| `MainActivity.kt` | Home: Videos / Folders / Music / More with floating rounded bottom bar, search, permission flow, video options (details/share/convert/private), thumbnails |
| `PlayerActivity.kt` | Video player: controller UI, gestures, lock, speed, PiP, resume, fullscreen |
| `MusicActivity.kt` | Music player: album art (embedded picture), transport, seek |
| `PlaybackService.kt` | `MediaSessionService` + the one shared ExoPlayer; both player screens connect via `MediaController` — background play + media notification |
| `MediaStoreHelper.kt` | MediaStore-only queries (videos, audio, folders, formatting) |
| `PrivateStore.kt` / `PrivateActivity.kt` | PIN-gated private section, internal-storage copies |
| `Converter.kt` | MediaExtractor + MediaMuxer audio extraction (no re-encode) |
| `Prefs.kt` | Settings, resume positions, PIN hash (SHA-256) |
| `CrashLog.kt` / `AppLog.kt` / `ConsoleActivity.kt` | Crash capture to file + next-launch dialog; in-app log with viewer (Copy/Clear) |
| `Ui.kt` | Programmatic view helpers (cards, buttons, colours) |
| `SettingsActivity.kt` | Default speed, resume on/off, theme info, console, crash log, about |

UI is hand-built native Views in Kotlin (no Compose, no XML layouts):
light theme, one orange accent (`#E8590C`), white cards with 18dp corners,
floating rounded bottom navigation, video thumbnails on rows, and 26
single-colour vector drawable icons (play, folder, music, search, lock,
share, convert, settings, PiP, speed, shield, console, …). No emojis
anywhere (scan: 0 hits). Labels are English-primary with Bengali subtitles
on headers/sections.

## Feature status

| # | Feature | Status | Notes |
|---|---|---|---|
| 1 | Auto-detect videos (MediaStore, device + SD), Videos + Folders tabs, thumbnails/duration/size/resolution | Done | Merged `EXTERNAL_CONTENT_URI` covers internal + SD volumes; `READ_MEDIA_VIDEO`/`READ_MEDIA_AUDIO` (API 33+), `READ_EXTERNAL_STORAGE` maxSdk 32 below that |
| 2 | Video player: tap controls, seek bar, next/prev queue, fullscreen + landscape, lock, speed 0.5x–2x, resume, gestures (brightness L / volume R / horizontal seek + preview / double-tap ±10s) | Done | Resume position persisted per media URI, saved while playing and on stop, cleared at end, toggleable in Settings |
| 3 | Background play via MediaSessionService + media notification (play/pause/next/prev) | Done | Default Media3 media notification from the session service |
| 4 | Floating play: real Android PiP (button + auto on leave while playing) | Done | Aspect ratio from the actual video; controls hidden in PiP |
| 5 | Music: MediaStore audio list, player screen with album art, queue = list, shared background service | Done | Art from embedded picture via MediaMetadataRetriever |
| 6 | Private folder: 4-digit PIN (SHA-256 hash), copy-in, list/play/delete inside | Done (copy semantics) | "Move to Private" **copies** into internal storage and leaves the original in the gallery untouched — by design, stated in the UI and here |
| 7 | Video → audio converter to `Downloads/SmartPlayer/*.m4a`, MediaExtractor+MediaMuxer, progress dialog | Done | Bit-exact audio-track copy, no re-encode; the file is M4A (AAC/MP3 track as stored), not a re-encoded MP3 |
| 8 | Search videos + music by name (music also by artist) | Done | Live filter from the home search bar |
| 9 | Share via system share sheet; details dialog (name, path, size, duration, format, resolution) | Done | Shares the MediaStore content URI with read grant |
| 10 | Settings: default speed, resume on/off, accent/theme info, about/version, Console, crash-log view | Done | |

## Honest limits

- **Formats:** playback is exactly what Media3 1.4.1 + the device's
  platform decoders support (MP4/H.264/H.265, WebM, MKV containers etc.).
  Extension renderers are preferred, but with no bundled FFmpeg, exotic
  codecs (e.g. some AVI/AC3/DTS/RealMedia files) may have no audio or fail.
- **Private folder:** copy-only (original is never deleted from
  MediaStore), so private videos use double storage until the user deletes
  the original themselves in their gallery app.
- **Converter:** output container is `.m4a` (MPEG-4) because MediaMuxer
  writes MP4-family output; the audio stream itself is copied unchanged.
- Verification here is compile-level (aapt2 + standalone kotlinc against
  the real AARs). On-device behaviour (gestures, PiP, notification) still
  needs the user's phone test after the GitHub build.

## Local verification (fresh dir `~/workspace/allplay-verify-v1/`)

| Check | Result |
|---|---|
| Media3 1.4.1 POMs/AARs fetched fresh from Google Maven (+ core 1.8.0, media 1.7.0, recyclerview 1.3.0, annotation, guava 33.0.0-android, kotlin-stdlib 2.0.20 from Maven Central) | OK — 17 jars in `verify/jars/` |
| `aapt2 compile` of all app resources | OK |
| `aapt2 link` (android.jar API 34, R generated into `verify/gen/com/allplay/player/R.java` from THIS project's resources; verification-only manifest copy with `package=` injected, as AGP supplies it from `namespace` in real builds) | OK — badging: `com.allplay.player`, label `Smart Player` (re-verified after the rename: aapt2 compile+link OK, badging shows application-label:'Smart Player', Kotlin compile-check 0 errors, 35 classes), minSdk 24, targetSdk 34 |
| Standalone Kotlin compile of ALL 18 app sources + generated R (kotlin-compiler-embeddable 2.0.20, real Media3/androidx classes.jars + android.jar) | **exit 0, 0 errors, 0 warnings**, 35 class files produced |
| Emoji scan of all Kotlin sources, layouts and values | **0 hits** |
| Gradle wrapper present | `gradlew` (genuine 8.7 script, 8,714 bytes, executable) + `gradle/wrapper/gradle-wrapper.jar` (43,453 bytes) + `gradle-wrapper.properties` (gradle-8.7-bin.zip) |

Gradle itself was not run locally (this sandbox blocks Gradle's network/
IPC); the GitHub Actions workflow is the real build.

## GitHub Actions (`.github/workflows/build.yml`)

- Triggers: push to `main` + `workflow_dispatch`; `contents: write`
- setup-java 17 (temurin) + setup-gradle 8.7
- `chmod +x gradlew` then `./gradlew assembleDebug --stacktrace`
- Uploads artifact with a **glob** path `app/build/outputs/apk/debug/*.apk`
- Publishes **Release v1.0** with the APK attached
  (softprops/action-gh-release@v2, same glob)

## Not done here (by design)

- No GitHub repo created, nothing pushed — the parent agent runs the
  GitHub stage next.
- No PLAYit branding, name, logo or assets used anywhere — feature parity
  only, original design.
