# Scrabble Lens: rules for working in this repo

Android app (Kotlin + Jetpack Compose + CameraX) that scores Polish Scrabble from board photos.

## Build & test

```bash
./gradlew testDebugUnitTest   # JVM unit tests, including the sample photos
./gradlew assembleDebug
./gradlew assembleRelease     # R8; signed with the release key if available
```

## Architecture

```
game/    rules without Android: Letters (default points), LetterValues (user changes),
         Board, Premium, MoveAnalyzer (compare + score)
vision/  photo -> tiles without Android: BoardLocator (grid), BoardReader (tiles, rotation,
         compareBoards), LetterReader (neural network; weights in assets/letters.bin)
data/    Game (players, turns, JSON), Store (SharedPreferences)
camera/  PhotoLoader        update/  AppUpdater, AppVersion        ui/  screens, ViewModels, theme
tools/   train_letters.py (makes letters.bin), setup-signing.sh
```

- `game/` and `vision/` stay free of Android classes, so that they run in unit tests.
- `LetterReader.kt` and `tools/train_letters.py` must agree on crop size, normalization, layers and
  class order. After retraining, run `SamplePhotosTest`.
- A tile confirmed in an earlier move is never changed by a later photo; contradictions are shown.
- Every string exists in `values/` and `values-pl/`.
- When a photo is read wrongly, add it to `app/src/test/resources` with a test.

## Versions, CI and updates (same scheme as vynify)

- `VERSION` holds `MAJOR.MINOR.PATCH`; `versionCode` is derived in `app/build.gradle.kts` and
  `update/AppVersion.kt` (keep in step). Bump it only in commits that change the app: breaking
  = major, `feat` = minor, anything else = patch. The commit summary ends with the new version.
- `.github/workflows/android.yml` tests every push. If `VERSION` is higher than the published one,
  it builds the APK and replaces the rolling `latest` release. The updater depends on its title
  `Latest build (1.2.3)` and the asset name `scrabble-lens.apk`.
- Nothing is published without the signing secrets (`SCRABBLE_LENS_KEYSTORE_BASE64`,
  `_KEYSTORE_PASSWORD`, `_KEY_ALIAS`, `_KEY_PASSWORD`). Never commit keys or tokens.
- The repo is public: the updater reads the release without a token. Keep it that way, and keep
  private data out of the repo (also in sample photos).

Commits follow Conventional Commits, one logical change each.
