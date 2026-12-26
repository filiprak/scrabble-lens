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
         Board, Premium, MoveAnalyzer (compare + score), MoveFinder (best moves for a rack),
         Lexicon (word graph in assets/words.bin)
vision/  photo -> tiles without Android: BoardLocator (grid), BoardReader (tiles, rotation,
         compareBoards), LetterReader (neural network; weights in assets/letters.bin)
scan/    without Android: Review (a move to check, and when it is certain), ScanQueue (photos waiting)
hand/    without Android: HandDetector (hand joints from two networks), OkSign
live/    LiveWatcher (when to take the photo, without Android), Speaker (Polish speech)
data/    Game (players, turns, JSON), Store (SharedPreferences)
camera/  PhotoLoader, LiteModel (runs .tflite)        update/  AppUpdater, AppVersion        ui/  screens, ViewModels, theme
tools/   train_letters.py (makes letters.bin), build_dictionary.py (makes words.bin),
         setup-signing.sh
```

- `game/`, `vision/`, `scan/` and `hand/` stay free of Android classes, so that they run in unit tests.
- `LetterReader.kt` and `tools/train_letters.py` must agree on crop size, normalization, layers and
  class order. After retraining, run `SamplePhotosTest`.
- `MoveFinder` scores moves by itself for speed and must agree with `MoveAnalyzer`; `MoveFinderTest`
  checks this over whole games.
- The word list is SJP.PL's, CC BY 4.0: keep the credit in Settings and the README, with its date.
- A player's rack is private: it is not saved and is forgotten when the turn ends.
- Photos are settled strictly in order, against the board left by the one before. While any waits,
  nothing else may change the game (`whenSettled`), or points would go to the wrong player.
- Only a `Review.isCertain` move counts without the user; when in doubt, ask.
- Don't add the MediaPipe library: it reports usage to Google and can't be told not to. The app
  uses only its networks; CI checks the APK for the reporting addresses.
- Speech is Polish, whatever the app's language (the words are); an English voice, with the words
  respelled by `Pronunciation`, is only the fallback. Live mode counts only certain moves too; an unclear photo
  is retaken once, then the user is asked.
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
