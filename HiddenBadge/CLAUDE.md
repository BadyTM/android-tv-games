# Hidden Badge

Western card game with secret roles for 4 to 7 players. The TV is the shared
table, every player plays on their own phone. Shared TV and environment rules
are in `../CLAUDE.md`. Rules of the game, privacy and phases are in `GAME_PLAN.md`.

**State: phase 6 in progress. Whole games can be played, with all characters, sounds and animations.
Own pictures, icon and banner are missing, and it was not tried on the stick.**

## Exceptions from the shared rules
- The remote controls only the menu, settings, pause and moving a player to
  another phone. The game itself needs phones, because cards and roles are secret.
- Touch is used on the phones, never on the TV.

## Privacy, the most important rule
- A phone gets only what its player may know. Never send more and hide it in the page.
- Nothing may be revealed indirectly either, see "Privacy" in `GAME_PLAN.md`.
- `rules/` has the whole truth. Only `PublicView` and `PlayerView` leave it. The TV
  draws from `PublicView`, a phone gets `PublicView` and its own `PlayerView`.
- Never log hands, roles, the deck or phone ids.
- Every new card, character or message needs a test that it does not leak.

## Original work
The repo is public. The name, card names, characters, texts, pictures and sounds are our own.
Never copy them from a published game, and do not name one in the code or the docs.

## Tech
- Kotlin only. Drawing with a custom `View` + `Canvas`, no Compose, no game engine.
- In-game text in English. TV texts in `res/values/strings.xml`, phone texts in the page.
- Package `en.hiddenbadge`, min SDK 26, one module: `app`.
- AGP 9 has built-in Kotlin support. Don't add the
  `org.jetbrains.kotlin.android` plugin.
- Library versions live in `gradle/libs.versions.toml`.
- Ask before adding any runtime library.

## Architecture
Sources are in `app/src/main/java/en/hiddenbadge/`:
- `rules/`: state, legal actions, applying actions, views. Pure Kotlin, no
  `android.*` imports. State is immutable, shuffling is injected.
- `ui/`: `GameSession` (menus, answers of the phones, what happened), `GameView` (the table),
  `TableText` (sentences), `CardLook` (names and icons), `CharacterLook`, `Moment` (how each event looks
  and sounds), `GameAnimation` (shows them one by one, pure Kotlin), `SoundPlayer`.
  The sounds in `res/raw/` were synthesized for this game, no third-party audio.
  The icons are in `res/drawable/icon_*.xml` and the same ones in the page.
- `remote/`: `PhoneServer`, `PhoneRoster` (seats, locked during a game), `SavedSeats`, `QrCode`,
  `PhoneState` (what the phones show). Pure Kotlin.
  The page is `res/raw/phone.html`.
- `GameStorage`: the unfinished game with seats and names of the phones, number of players, sound.

The UI and the page never decide rules. They offer the actions that `rules/`
lists, and the server checks each one again.

## Code copied from Ludo
Until the shared module exists, copied files stay as close to Ludo as possible.
Every difference is written down in `GAME_PLAN.md`. Don't change Ludo from here.

## Commands
Run from this folder (in PowerShell use `.\gradlew`):
- Tests: `./gradlew testDebugUnitTest`
- Balance of the characters: set `HIDDEN_BADGE_GAMES=40000` and run
  `./gradlew testDebugUnitTest --tests '*BalanceTest' -i`. Takes half a minute and prints a table.
- Debug APK: `./gradlew assembleDebug`
- Install to the running emulator: `./gradlew installDebug`. To the stick only when Mirek asks.

## Trying it with more phones
- Forward several ports to the one port of the game in the emulator, such as
  `adb forward tcp:9001 tcp:8081`, `adb forward tcp:9002 tcp:8081`. Open
  `http://127.0.0.1:9001` and so on. Each port has its own storage in the
  browser, so it acts as another phone.
- Back up the saved data of the game first and put it back afterwards.

## Git
This folder is part of the shared repo in the parent folder. See `../CLAUDE.md`.
