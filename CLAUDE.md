# Android TV games workspace

Small Android TV games by Mirek (solo developer, works with AI agents).
Made for personal use. The source is public on GitHub as a hobby portfolio, but
the games are not released, so skip store, release signing and marketing work.
Each subfolder is a separate Gradle project. All games share one git repo,
rooted in this folder. Never run `git init` inside a game folder.

## Projects
| Folder | What it is | Status |
|---|---|---|
| `Ludo` | Ludo-style board game ("Člověče, nezlob se") for 2 to 6 players | Phase 6 |
| `HiddenBadge` | Western card game with secret roles for 4 to 7 players, each on their own phone | Phase 2, phones show cards, not playable yet |

Read the project's own `CLAUDE.md` and `GAME_PLAN.md` before working in it.
Work only in the project the task is about.

## Environment
- Windows, Android Studio, bundled JDK.
- Machine-specific paths and quirks are in `CLAUDE.local.md` (not in git).

## Target device
- Xiaomi TV Stick 4K (2nd Gen): Google TV, Cortex-A55, 2 GB RAM, weak GPU.
- Development runs in the Television (1080p) emulator. Emulator speed says
  nothing about speed on the stick.

## Tech
- Kotlin for everything: game code, tests and Gradle scripts (`.kts`). No Java.
- Prefer the Kotlin standard library and the Android SDK over extra libraries.

## TV rules for every game
- Everything works with D-pad, OK and Back. No touch, no mouse.
- The focused item is always obvious, and not by color alone.
- Keep content inside a 5% margin on each side.
- Text is readable from 3 meters: at least 32 px on a 1080p screen.
- Compute sizes from the view size, never hardcode screen pixels.
- Landscape only, fully offline, no accounts, ads or tracking.
- Manifest: `LEANBACK_LAUNCHER`, 320x180 banner, touchscreen `required="false"`.
- No allocations in `onDraw`. Redraw only when something changes.

## Git
- One public GitHub repo for all games. Push only when Mirek asks.
- Everything committed is visible to anyone: no personal data, local paths,
  passwords, tokens or third-party assets without a suitable license.
- Keep `README.md` current when a game's status changes.
- Commit after each finished, tested step. Start the message with the game's
  folder name, e.g. `Ludo: add capture rule`.
- One commit touches one game, plus shared files if needed.
- Never commit `local.properties`, keystores, build output, passwords or tokens.

## How to work
- Do only the current phase of `GAME_PLAN.md`, then stop.
- Game rules are pure Kotlin with unit tests. Test rules before building UI.
- Run tests and a debug build before saying something is done.
- Say plainly what you did not test. Mirek does the visual check.
- Code, comments, docs and in-game text in English.
- Talk to Mirek in Czech, briefly.
- When code proves useful in a second game, suggest sharing it. Not earlier.
