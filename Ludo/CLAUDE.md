# Ludo

Ludo-style board game ("Člověče, nezlob se") for 2 to 6 players sharing one
TV remote. Shared TV and environment rules are in `../CLAUDE.md`.
Rules of the game and phases are in `GAME_PLAN.md`.

## Tech
- Kotlin only. Drawing with a custom `View` + `Canvas`, no Compose, no game engine.
- In-game text in English, kept in `res/values/strings.xml`.
- Package `en.ludo`, min SDK 26, one module: `app`.
- AGP 9 has built-in Kotlin support. Don't add the
  `org.jetbrains.kotlin.android` plugin.
- Library versions live in `gradle/libs.versions.toml`.
- Ask before adding any runtime library.

## Architecture
Sources in `app/src/main/java/en/ludo/`:
- `rules/`: game state, legal moves, applying moves. Pure Kotlin, no
  `android.*` imports. State is immutable, dice are injected.
- `ui/`: `GameSession` (what each button does, menus, no `android.*` imports),
  `GameAnimation` (timing, which sound when, also pure Kotlin), `GameView`
  (drawing, key input), `SoundPlayer`, board geometry.
- `remote/`: `PhoneServer` (small web server for phones on the same Wi-Fi),
  `PhoneRoster` (which phone plays for whom), `PhoneState` (what they show) and
  `QrCode`. Pure Kotlin. The page is `res/raw/phone.html`.
- `GameStorage`: unfinished game, sound, phone, names, player and piece count and colors in `SharedPreferences`.
- `res/raw/`: original sounds synthesized for this game, no third-party audio.
- `NameDialog`: types a name with the keyboard of the TV.
- `MainActivity`: hosts the view, handles the lifecycle and runs the phone server.

`Board` (in `rules/`) has the sizes that depend on the number of players and pieces, and
`BoardGeometry` (in `ui/`) computes where the fields are for any number of seats.

`rules/` knows only seats A to F. Their colors (`PieceColor`) belong to `ui/`.

The UI never decides rules. It asks `rules/` for legal moves and draws the
resulting state.

## Commands
Run from this folder (in PowerShell use `.\gradlew`):
- Tests: `./gradlew testDebugUnitTest`
- Debug APK: `./gradlew assembleDebug`
- Install to the running emulator or stick: `./gradlew installDebug`

## Git
This folder is part of the shared repo in the parent folder. See `../CLAUDE.md`.
