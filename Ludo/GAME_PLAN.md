# Ludo: game plan

**Goal:** a board game for two to six people on the couch, passing one remote.
Personal use only.
**Name:** Ludo.

## Rules, version 1
Defaults to start with. Change them here first, then in code and tests.

**Setup**
- Up to 4 players: a cross with a track of 40 fields and four seats around it.
  5 players: a star with 50 fields and five seats. 6 players: 60 fields, six seats.
- Every seat has a color, 4 pieces and 4 home fields. A shorter game can be played
  with 1 to 3 pieces and the same number of home fields. The start fields are 10 apart.
- Every player has one seat. 2 players sit opposite each other, 3 players leave
  the last seat empty. Fields of empty seats are grey.
- Players can have names of up to 12 characters. Without one they are Player 1 and so on.
- Players choose their colors before the game: red, orange, yellow, green, teal,
  blue, purple, pink, black. A color can be used only once.
- Player 1 starts, then clockwise around the board, so players always alternate.

**Turn**
- One six-sided die. A 6 gives another roll after the move.
- With no piece on the track and no legal move at home, up to 3 rolls to get
  a 6.
  A roll that can move a piece at home must be used and ends the tries.
- A 6 can bring a piece onto its start field. It is not mandatory if another
  move is legal.
- A 6 that cannot be used passes the turn, with no extra roll.
- If any move is legal, one must be made. Otherwise the turn passes.

**Landing**
- Landing on an opponent's piece sends it back to its yard.
- A field with your own piece is blocked.
- Passing over pieces is allowed, on the track and at home.
- Home needs an exact count. Moves beyond the last home field are illegal.

**End**
- The player who gets all their pieces home first wins and the game ends.

## Controls
- OK: roll the die, confirm the selected piece.
- Left / Right: switch between pieces that can move.
- OK, Left or Right during an animation only skips it.
- Up / Down: move in a menu. Left / Right: change the selected setting.
- The app always opens in the main menu: continue (only with an unfinished
  game), new game, sound, phone, quit.
- Phones: when turned on in the menu, the TV shows a QR code with its address for
  phones on the same Wi-Fi. Everyone picks their player and then rolls, picks a
  piece and passes on their own phone, only when on turn. One phone can also play
  for everybody without a phone. The remote keeps working for every player.
- Before a game every phone has a Ready button. When all connected phones are ready,
  the unfinished game continues, or a new one starts from the setup screen. Players
  without a phone are not waited for, and the remote can start the game at any time.
- The TV screensaver stays off during a game, until nothing has happened for 30 minutes.
- A phone that was locked or reloaded stays the same player. When it is away for
  25 seconds, another phone can take its place.
- New game first opens a setup screen: number of players and pieces, their colors (Left / Right)
  and names (OK), then play. Names and colors can be set on the phones too, whenever a menu is open.
  A phone that changes its player takes the name along. An
  unfinished game is kept until play is pressed.
- Back: opens the main menu, from the game and from the win screen. On the setup
  screen it goes one step back, in the main menu it quits.

## Phases

### Phase 1: foundation
- [x] Git repo in the parent folder (if missing), first commit of the clean template
- [x] Manifest set up for TV, with a simple original banner
- [x] `MainActivity` and `GameView` drawing the empty board
- [x] All rules above in `rules/`, covered by unit tests
- [x] Unused template dependencies and example tests removed
- [x] Tests and debug build pass

**Check:** the app starts in the TV emulator and shows the whole board.

### Phase 2: playable
- [x] Pieces, die, current player and selected piece are drawn
- [x] Full game playable with the remote, from first roll to win screen
- [x] Pause menu (later replaced by the main menu)

**Check:** one full game can be finished with the remote only.

### Phase 3: feel
- [x] Piece and die animations, short enough not to slow the game
- [x] Sounds with a mute option
- [x] Save on pause and resume after restart
- [x] Main menu, 2 to 4 players

### Phase 4: optional twists, only when Mirek asks
- [x] Choosing player colors on the setup screen
- Two dice and a choice of which piece uses which
- Special fields: shield, swap places, extra roll
- [x] Short mode with fewer pieces

### Phase 5: phones as controllers
Over the home Wi-Fi, with a web page served by the game. Nothing to install on
the phone, no internet, no extra libraries.

Trial version:
- [x] One phone can roll, pick a piece and pass for whoever is on turn
- [x] Tried with a real phone and the stick

Full version:
- [x] Every phone picks its player, others only watch whose turn it is
- [x] QR code instead of typing the address
- [x] Tried with more real phones

Known limit: Android 17 TVs need the local network
permission. The stick has Android 14.

### Phase 6: names and more players
- [x] Names of the players, typed on the TV or on the phones
- [x] Boards for 5 and 6 players

## Not doing
Online play, accounts, AI opponents, store release.
