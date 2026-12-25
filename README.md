# Scrabble Lens

Android app that scores Polish Scrabble from photos of the board. After each move, take a photo:
the app compares it with the previous position, finds the new tiles, and counts the points.

- Finds the board in the photo by itself (any rotation); the corners can also be placed by hand
- Reads all 32 Polish letters and blanks on the phone, without a network connection
- Scores the new word, the cross words, premium squares and the 50 points for 7 tiles
- Every reading can be checked and corrected before it counts
- Can join a game in progress: enter the points so far, photograph the board, and go on from there
- 1 to 4 players, move history, pass, undo; Polish and English
- Updates itself from this repository's releases

It knows the standard 15x15 board with the current Polish letter values, which can be changed in
Settings. It doesn't check words
against a dictionary, and it doesn't subtract the tiles left on the racks at the end of the game.

Requires Android 10 or newer.

## Install and update

1. Once, on a computer with a JDK and the GitHub CLI: `tools/setup-signing.sh`. It creates the
   signing key, stores it in the repository secrets and starts a build. Back up
   `~/.android-keys/scrabble-lens`.
2. On the phone, signed in to GitHub, install `scrabble-lens.apk` from the
   [latest release](https://github.com/filiprak/scrabble-lens/releases/tag/latest).
3. While the repository is private, add a GitHub token in the app's Settings: a
   [fine-grained token](https://github.com/settings/personal-access-tokens/new) for this
   repository only, with read-only **Contents** access. A public repository needs no token.

Later versions are offered in the app: raise `VERSION` and push to `main`.

## Photos

Have the whole grid in the frame, from above, in even light. A lamp reflected in the board or the
tiles is the most common reason for a wrong reading.
