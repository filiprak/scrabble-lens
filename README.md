# Scrabble Lens

Android app that scores Polish Scrabble from photos of the board. After each move, take a photo:
the app compares it with the previous position, finds the new tiles, and counts the points.

- Finds the board in the photo by itself (any rotation); the corners can also be placed by hand
- Reads all 32 Polish letters and blanks on the phone, without a network connection
- Scores the new word, the cross words, premium squares and the 50 points for 7 tiles
- Suggests the best-scoring words for your letters and the current board, offline
- Take one photo and play on: photos are read in the background, one after another. Clear moves
  count by themselves and can be undone; unclear ones wait for a check, and Settings can require
  one for every move
- Can join a game in progress: enter the points so far, photograph the board, and go on from there
- 1 to 4 players, score table with every move and the sums, pass, undo; Polish and English
- Updates itself from this repository's releases

It knows the standard 15x15 board with the current Polish letter values, which can be changed in
Settings. It warns about words missing from the dictionary but doesn't reject them, and it doesn't
subtract the tiles left on the racks at the end of the game.

Requires Android 10 or newer.

## Install and update

1. Once, on a computer with a JDK and the GitHub CLI: `tools/setup-signing.sh`. It creates the
   signing key, stores it in the repository secrets and starts a build. Back up
   `~/.android-keys/scrabble-lens`.
2. On the phone, download and install
   [scrabble-lens.apk](https://github.com/filiprak/scrabble-lens/releases/download/latest/scrabble-lens.apk).

Later versions are offered in the app: raise `VERSION` and push to `main`.

## Photos

Have the whole grid in the frame, from above, in even light. A lamp reflected in the board or the
tiles is the most common reason for a wrong reading.

## Dictionary

Suggestions use the [SJP.PL game dictionary](https://sjp.pl/sl/growy/), release 2026-12-04, under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). `tools/build_dictionary.py` drops words
that can't be played and packs the rest into `app/src/main/assets/words.bin`. The list may differ
from OSPS, the official Polish Scrabble dictionary.
