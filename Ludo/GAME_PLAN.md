# Ludo: game plan

**Goal:** a board game for two to four people on the couch, passing one remote.
Personal use only.
**Name:** Ludo.

## Rules, version 1
Defaults to start with. Change them here first, then in code and tests.

**Setup**
- Track of 40 fields, 4 colors, 4 pieces per color, 4 home fields per color.
- 2 players: two opposite colors each, by default player 1 has red and yellow,
  player 2 has blue and green.
- 3 players: one color each, by default red, blue and yellow. The last color does
  not play.
- 4 players: one color each.
- Players choose their colors before the game. Taking someone's color swaps them.
- Player 1 starts, then clockwise around the board: red, blue, yellow, green.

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
- A field with your own piece, of any of your colors, is blocked.
- Passing over pieces is allowed, on the track and at home.
- Home needs an exact count. Moves beyond the last home field are illegal.

**End**
- A color with all 4 pieces home is skipped.
- The player who gets all their colors home first wins and the game ends.

## Controls
- OK: roll the die, confirm the selected piece.
- Left / Right: switch between pieces that can move.
- OK, Left or Right during an animation only skips it.
- Up / Down: move in a menu. Left / Right: change the selected setting.
- The app always opens in the main menu: continue (only with an unfinished
  game), new game, sound, quit.
- New game first opens a setup screen: number of players, their colors, then play. An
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

### Phase 4: optional twists, only when Mirek asks (current)
- [x] Choosing player colors on the setup screen
- Two dice and a choice of which piece uses which
- Special fields: shield, swap places, extra roll
- Short mode with fewer pieces

## Not doing
Online play, accounts, AI opponents, phone controllers, store release.
