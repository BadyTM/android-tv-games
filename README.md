# Android TV Games

Small offline games for Android TV and Google TV, written in Kotlin and played
with the TV remote or phones. A hobby project I work on in my free time.

## Games

| Game | Description | Status |
|---|---|---|
| [Ludo](Ludo) | Ludo-style board game for two to six players, with one shared remote or their own phones | Finished |
| [Hidden Badge](HiddenBadge) | Western card game with secret roles for four to seven players. The TV is the table, everyone holds their cards on a phone | In progress, playable with the first nine characters |

## Tech

- Kotlin, custom `View` and `Canvas` rendering, no game engine
- Game rules in pure Kotlin, separate from the UI
- Target device: Xiaomi TV Stick 4K (2nd Gen)

## Running a game

1. Open the game's folder, such as `Ludo`, in Android Studio.
2. Start an Android TV emulator or connect a TV device over `adb`.
3. Press **Run**, or use `./gradlew installDebug` in that folder.
