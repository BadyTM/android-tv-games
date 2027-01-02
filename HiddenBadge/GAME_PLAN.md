# Hidden Badge: game plan

**Goal:** a western card game with secret roles for 4 to 7 people on the couch.
The TV is the table, cards are held on phones. Personal use only.
**Name:** Hidden Badge, folder `HiddenBadge`, package `en.hiddenbadge`.

The flow of the game, the numbers of roles and the numbers of cards were checked against
the official rules and FAQ of the card game that inspired it. Everything else is our own:
names, characters and their powers, texts, pictures, suits and values.

## Rules, version 1

Change them here first, then in code and tests.

### Roles

| Players | Marshal | Ranger | Bandit | Drifter |
| ------- | ------- | ------ | ------ | ------- |
| 4       | 1       | 0      | 2      | 1       |
| 5       | 1       | 1      | 2      | 1       |
| 6       | 1       | 1      | 3      | 1       |
| 7       | 1       | 2      | 3      | 1       |

- **Marshal** is known to everybody. Wins when all Bandits and the Drifter are out.
- **Rangers** win together with the Marshal, even when they are already out.
- **Bandits** win when the Marshal is out, even when they are already out.
- **Drifter** wins only as the last player in the game.

### Setup

- Roles are dealt at random. Everybody except the Marshal keeps theirs secret.
- Everybody gets one random character, which is public. It sets the lives, 3 or 4.
  The Marshal has one more. This is also the most lives a player can ever have.
- Everybody gets as many cards as they have lives.
- The Marshal starts, then clockwise.

### Turn

1. Check the Bomb, then the Handcuffs.
2. Draw 2 cards.
3. Play any number of cards, but only one Fire card.
4. Discard down to the hand limit, which is the current number of lives.

Equipment stays on the table in front of a player. Nobody may have two with the same name,
and only one weapon. A new weapon replaces the old one.

### Distance

- Number of places to the other player, the shorter way around. Players who are out are skipped.
- A Skittish Horse adds 1 for everybody who looks at its owner. A Spyglass takes 1 away for
  everybody its owner looks at. Distance is never below 1.
- A weapon only says how far a Fire card reaches. It does not change the distance.
- Without a weapon card a player has the Old Revolver with reach 1. It cannot be taken away.

### Cards, 80 in total

Played and discarded:

| Card          | Count | What it does                                                                             |
| ------------- | ----- | ---------------------------------------------------------------------------------------- |
| Fire          | 25    | A player in reach loses 1 life unless they dodge                                         |
| Dodge         | 12    | Stops a Fire card or Crossfire aimed at you, in any turn                                 |
| Cola          | 6     | Gives you 1 life. In any turn when you are losing the last one                           |
| Campfire Stew | 1     | Everybody in the game gets 1 life                                                        |
| Supply Crate  | 2     | Draw 2 cards                                                                             |
| Gold Shipment | 1     | Draw 3 cards                                                                             |
| Market Day    | 2     | One card per player is turned up. Everybody takes one, starting with you                 |
| Pickpocket    | 4     | Take a card from a player at distance 1                                                  |
| Sabotage      | 4     | Any player loses a card                                                                  |
| Crossfire     | 1     | Everybody else must dodge or lose 1 life. Not a Fire card                                |
| Ambush        | 2     | Everybody else discards a Fire card or loses 1 life                                      |
| Duel          | 3     | You and any player take turns discarding a Fire card, they begin. Who stops loses 1 life |

Equipment:

| Card           | Count | What it does                                                                                                                                                    |
| -------------- | ----- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Twin Pistols   | 2     | Reach 1, any number of Fire cards in a turn                                                                                                                     |
| Long Revolver  | 3     | Reach 2                                                                                                                                                         |
| Saddle Rifle   | 1     | Reach 3                                                                                                                                                         |
| Hunting Rifle  | 1     | Reach 4                                                                                                                                                         |
| Buffalo Rifle  | 1     | Reach 5                                                                                                                                                         |
| Skittish Horse | 2     | Others are 1 farther from you                                                                                                                                   |
| Spyglass       | 1     | You are 1 closer to others                                                                                                                                      |
| Water Trough   | 2     | When you need to dodge, flip a card. Hearts dodge for you                                                                                                       |
| Handcuffs      | 3     | Put on any player except the Marshal. Before their turn they flip a card. Without hearts they lose the turn. Always discarded after that                        |
| Bomb           | 1     | Put in front of you. From your next turn on, its owner flips a card. Spades 2 to 9 take 3 lives and the bomb is discarded. Otherwise it goes to the next player |

- Pickpocket and Sabotage take a random card from the hand, or a chosen one from the table.
- Dodges and the Water Trough do nothing against an Ambush or in a Duel.
- Fire cards discarded in a Duel or Ambush do not count as the one Fire card of a turn.
- To flip means to turn up the top card of the deck, use its suit and value, and discard it.
- When the deck is empty, the discard pile is shuffled and becomes the deck.

The number of each weapon is our choice. The official text confirms only the other cards and 8 weapons together.

### Suits and values

Used only for flips. Our own table: 20 cards of each suit, 12 of 80 explode, 1 of 4 is hearts.
S spades, H hearts, D diamonds, C clubs.

| Card           | Count | Suits and values                                                 |
| -------------- | ----- | ---------------------------------------------------------------- |
| Fire           | 25    | S 2 3 4 7 8 9 10, H 2 3 7 8 9 10, D 2 3 7 8 9 10, C 2 3 7 8 9 10 |
| Dodge          | 12    | S 5 9 J, H 4 9 J, D 4 9 J, C 4 9 J                               |
| Cola           | 6     | S Q, H 5 Q, D 5 Q, C 5                                           |
| Campfire Stew  | 1     | C Q                                                              |
| Supply Crate   | 2     | S 10, H 10                                                       |
| Gold Shipment  | 1     | D 10                                                             |
| Market Day     | 2     | S 6, C 10                                                        |
| Pickpocket     | 4     | S K, H 6, D 6, C 6                                               |
| Sabotage       | 4     | S J, H K, D K, C K                                               |
| Crossfire      | 1     | H J                                                              |
| Ambush         | 2     | D J, C J                                                         |
| Duel           | 3     | S 7, H 7, D 7                                                    |
| Twin Pistols   | 2     | S A, C 7                                                         |
| Long Revolver  | 3     | H A, D A, C A                                                    |
| Saddle Rifle   | 1     | S Q                                                              |
| Hunting Rifle  | 1     | H Q                                                              |
| Buffalo Rifle  | 1     | D Q                                                              |
| Skittish Horse | 2     | S 8, C Q                                                         |
| Spyglass       | 1     | H 8                                                              |
| Water Trough   | 2     | D 8, C 8                                                         |
| Handcuffs      | 3     | S 6, H 6, D 6                                                    |
| Bomb           | 1     | C 6                                                              |

### Losing lives and being out

- Who loses the last life may save themselves at once with Colas. They need enough of them
  to have at least 1 life again, for example two when 3 lives are lost from 2.
- Otherwise they are out. Their role is shown and all their cards are discarded.
- Whoever puts a Bandit out draws 3 cards.
- A Marshal who puts a Ranger out discards all cards from the hand and the table.
- The one who played the card is responsible. Nobody is for the Bomb, nor when
  somebody loses a Duel that they started.
- With 2 players left, a Cola gives nothing. Campfire Stew still works.

### End

Checked each time somebody is out:

- The Marshal is out: the Drifter wins if they are the only one left, otherwise the Bandits win.
- All Bandits and the Drifter are out: the Marshal and the Rangers win.
- When the game is over, the roles of all players are shown to everybody.

### Characters

Our own cast. How often they win is measured under "Balance".
This table decides, the pictures in `docs/` follow it.

Approved:

| Character       | Lives | Power                                                                                             |
| --------------- | ----- | ------------------------------------------------------------------------------------------------- |
| Quickdraw Quinn | 4     | May play any number of Fire cards in a turn                                                       |
| Shadow Sorrel   | 3     | Everybody sees him 1 farther                                                                      |
| Farsight Finn   | 4     | Sees everybody 1 closer                                                                           |
| Old Ezra        | 4     | Draws a card for each life he loses                                                               |
| Mayor Bellamy   | 4     | Draws a card when his hand is empty                                                               |
| Scrap Hattie    | 4     | May discard 2 cards from her hand to get 1 life, at any time                                      |
| Madame Vesper   | 4     | Reveals the second card he draws; a red one earns him a bonus card                                |
| Ducking Dale    | 4     | Fire and Dodge are interchangeable for her                                                        |
| Thorn Avery     | 3     | When a player's card hurts him, he takes a random card from that player's hand for each life lost |
| Doc Marigold    | 4     | His first draw can come from another player's hand, at random                                     |
| Tilly Tubbs     | 4     | Has a permanent built-in Water Trough, which adds up with a real one                              |
| Penny Ledger    | 4     | Sees the top three cards, keeps two and puts one back on top                                      |
| Two-Coin Tobias | 4     | Flips two cards instead of one and picks the result                                               |
| Grit Callahan   | 4     | His first draw can be the top discard                                                             |
| Iron Greta      | 4     | It takes two Dodges to stop her Fire                                                              |
| Crow Abernathy  | 4     | Collects all cards of anyone who is eliminated                                                    |

### Balance

Measured by `BalanceTest` with 40 000 games of each size. The players are simple programs that know only
what a real player would. 1.00 means winning as often as the average of the same role in a game of the same size.

| Character       | Wins | Character       | Wins |
| --------------- | ---- | --------------- | ---- |
| Old Ezra        | 1.18 | Two-Coin Tobias | 1.00 |
| Doc Marigold    | 1.13 | Mayor Bellamy   | 0.99 |
| Madame Vesper   | 1.05 | Ducking Dale    | 0.97 |
| Tilly Tubbs     | 1.04 | Penny Ledger    | 0.97 |
| Iron Greta      | 1.02 | Quickdraw Quinn | 0.95 |
| Scrap Hattie    | 1.01 | Shadow Sorrel   | 0.92 |
| Crow Abernathy  | 1.01 | Thorn Avery     | 0.88 |
| Farsight Finn   | 1.00 | Grit Callahan   | 0.86 |

- Nobody is far off, so the powers stay as they are. The test fails below 0.70 or above 1.35.
- Callahan wins as often when he never uses his power. The top discard is rarely worth taking.
- People play differently, so this cannot replace real games.

## Unclear situations

"FAQ" means that the official answer is used. The others are proposals.

| Situation                                                       | What we do                                                                                                                                                                  |
| --------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Crossfire and Ambush                                            | Players answer one after another, clockwise from the one who played it. The end of the game is checked after each of them, so nobody is ever out at the same time           |
| A trough worked only partly                                     | The trough is flipped first. When it fails, a Dodge can still be played                                                                                                     |
| Cola with full lives or with 2 players left                     | Allowed, does nothing (FAQ). The phone says so first                                                                                                                        |
| Campfire Stew when losing the last life                         | Not allowed (FAQ)                                                                                                                                                           |
| Several Colas needed                                            | Asked one by one. Who stops, or has too few, is out                                                                                                                         |
| Putting a Bandit out with Crossfire or Ambush                   | Counts for the one who played it (FAQ)                                                                                                                                      |
| Losing one's own Duel                                           | No reward and no penalty for anybody (FAQ)                                                                                                                                  |
| Somebody is out in their own turn                               | The turn ends at once                                                                                                                                                       |
| The Bomb puts its owner out                                     | The bomb is discarded with the rest, the turn goes to the next player                                                                                                       |
| Deck and discard pile are both empty                            | Draw as many as there are. A flip without a card fails                                                                                                                      |
| Market Day with too few cards                                   | As many as there are are turned up. Who has nothing to take is skipped                                                                                                      |
| Pickpocket or Sabotage on a player without cards, or on oneself | Not offered                                                                                                                                                                 |
| Handcuffs on somebody who has them                              | Not offered, they would have two of the same name                                                                                                                           |
| Order of the discarded cards of a player who is out             | First the hand, then the table. Official rules let them choose, but it matters too little to wait for it                                                                    |
| Doc Marigold                                                    | Asked before drawing in the own turn. Any player with cards in the hand, at any distance. The second card comes from the deck. Not offered when nobody has any              |
| Ducking Dale                                                    | Also in a Duel, Ambush and Crossfire. A Dodge played as Fire counts as the one Fire card of the turn. The question is the same as for everybody                             |
| Tilly Tubbs                                                     | The built-in trough is not a card, so it cannot be taken or discarded. It is flipped first, then the real one, then a Dodge can be played                                   |
| Two-Coin Tobias                                                 | For every flip of the Water Trough, Handcuffs and Bomb. Both cards are turned up and discarded, then the result is picked. A single card left counts as it is               |
| Scrap Hattie                                                    | Also in turns of others and when losing her last life, where it works even with 2 players left. Never above her most lives. She waits until a card being played is finished |
| Old Ezra losing the last life                                   | He draws only after he has saved himself, one card for each life lost                                                                                                       |
| Mayor Bellamy in the middle of a Duel or another card           | He draws when it is finished and his hand is still empty                                                                                                                    |
| Iron Greta                                                      | Only Fire cards, not Crossfire or a Duel. Hearts on a trough count as one Dodge. Both Dodges are played together, so one that is not enough stays in the hand               |
| Thorn Avery                                                     | Only if he survives. Crossfire, Ambush and somebody else's Duel count, the bomb and his own Duel do not                                                                     |
| Crow Abernathy and a reward                                     | First Crow takes the cards from the hand and the table into the hand, then the reward or the penalty is done. Cards that a Marshal loses as a penalty are discarded         |
| Grit Callahan                                                   | Asked before drawing in the own turn. The second card comes from the deck. Not offered when the discard pile is empty                                                       |
| Madame Vesper                                                   | Only when drawing in the own turn. Red is hearts and diamonds. The bonus card is not shown and brings no other one                                                          |
| Penny Ledger                                                    | Only when drawing in the own turn. With fewer than three cards left, keeps up to two of them                                                                                |
| Two characters act at once                                      | Clockwise from the player on turn                                                                                                                                           |
| A player has to leave                                           | From the pause menu, with a second confirmation. They are out as if by the Bomb, with nobody responsible and the role shown                                                                    |
| Somebody thinks for too long                                    | No time limit. The TV shows who the game waits for                                                                                                                          |
| Crow Abernathy is out himself                                   | His cards are discarded as usual                                                                                                                                            |
| Penny Ledger leaves while looking at the cards                  | All three go back on top of the deck in the same order                                                                                                                      |
| Scrap Hattie out of turn                                        | The player on turn can still answer, unless her trade took one of their choices away, such as the last cards to steal                                                       |
| Two-Coin Tobias and two flips that mean the same                | Not asked, because everybody can see that it does not matter                                                                                                                |
| A trough of Two-Coin Tobias against Iron Greta                  | The flip he picks counts as one Dodge at most                                                                                                                               |
| No characters yet (phases 1 to 3)                               | Everybody has 4 lives, the Marshal 5                                                                                                                                        |
| When the discard pile is shuffled                               | Only when a card is needed and the deck is empty                                                                                                                            |
| What a flip without a card means                                | The bomb does not explode and goes on, Handcuffs take the turn, the trough does not help                                                                                    |
| A weapon with the same name as the old one                      | Can be played, it replaces the old one                                                                                                                                      |
| Handcuffs on oneself                                            | Not offered                                                                                                                                                                 |
| Losing the last life with no cards in the hand                  | Asked as well, only two players left skip the question                                                                                                                      |
| The player on turn leaves while their card is being played      | The card stops. Somebody who is just losing the last life can still be saved. The rest of Market Day is discarded                                                           |

## Privacy

| What                                                                                                          | Where                                                                                                  |
| ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| Cards in the hand, cards just drawn                                                                           | Only the phone of the player                                                                           |
| Role                                                                                                          | Only the phone of the player, while the button is held. The Marshal, players who are out, and all roles after the end: everybody |
| What can be played now, and why something cannot                                                              | Only the phone of the player                                                                           |
| A card taken from a hand by Pickpocket, Doc Marigold, Thorn Avery or Crow Abernathy                           | Only both players. Others see that a card was taken                                                    |
| A card from a hand hit by Sabotage, flips, Market Day                                                         | Everybody, because they end face up                                                                    |
| The three cards that Penny Ledger looks at                                                                    | Only the phone of that player                                                                          |
| The second card drawn by Madame Vesper, a card that Grit Callahan takes from the discard pile                 | Everybody                                                                                              |
| The deck                                                                                                      | Nobody, not even in the page or the log. Everybody sees only the count                                 |
| Turn, characters, lives, number of cards, equipment, distance, top of the discard pile, what happens, winners | TV and all phones                                                                                      |

Nothing may be revealed indirectly:

- Everybody who is asked gets the question, even when they cannot do anything. The TV
  shows only "Waiting for Ben". The game never answers for a player, not even when there is one choice.
- The same for the last life: the question comes to everybody, with or without a Cola.
  It is skipped only when everybody can see that it is useless, which is with 2 players left.
- Phones of the others get no message that the one asked has opened a card or has nothing to play.
- Messages to the others have the same form for every secret choice.
- Refused actions are answered only to the phone that sent them.
- A phone without a player gets only public things, the same as the TV.
- New state goes to the phones after the TV has shown it, so that a flip is not spoiled.

Known limits: how long somebody thinks can be noticed, as at a real table. The page has no
encryption, because there is no certificate for an address at home, so somebody who records
the traffic of the home Wi-Fi could read it.

## Phones

- Same as in Ludo: a QR code on the TV, a page served by the game, nothing to install.
- Everybody picks a free seat and a name before the game. It starts when every seat has a phone and all are ready.
- Every phone has a long random id, which opens its seat. It is never sent to other phones
  nor shown. It is saved with the game on the TV, so that a locked phone, a reloaded page or a
  restarted game gives the same player back.
- **Another phone never gets a player by itself during a game**, however long the old one is away.

### Moving a player to another phone

1. The new phone opens the page and picks "I am Anna, on a new phone". It shows a 4-digit
   code and nothing else of the game.
2. The TV shows a small note. The game goes on.
3. Somebody opens the pause menu on the TV, picks "Move Anna to phone 4821" and confirms. Back is the default.
4. The seat is bound to the new phone. The old one loses it at once, its cards disappear from the
   screen and it says what happened. The TV tells everybody that Anna has moved.

While the game is paused, the phones show no cards. After a restart somebody has to pick Continue on the TV first.

Only a request with the matching code can be confirmed, one for each phone, and it ends after 2 minutes.
The same way helps when the address of the TV changes, because the browser then forgets the id.

### Phones wait for the TV

The TV shows what happened one thing after another. The phones get the new state only after that,
so that nobody reads the result of a flip on a phone first. The phone that answered cannot answer again meanwhile.
Arrows, OK or Back on the remote skip the rest. The game is saved at once, before the animation.
The roles of the living are shown only after the last thing that decided the game.

### How the game waits

- The state has a list of open decisions: who, what for, and which answers are legal. The game goes
  on when none is left. It is the same for playing a turn, dodging, Duel, Market Day and the last life.
- Scrap Hattie may also act when nobody asks her. Her actions have numbers of their own.
- Each decision has its own number. An answer must name it, so a late or double tap does nothing,
  and the answer of one player never spoils the tap of another.
- The phone gets the list of its legal actions and sends back the place of one of them.

### Page

- Cards are at least 150 px wide, with a name, a picture and what they do in one line.
  A tap opens a card with its full text, possible targets and the Play button, so nothing is played by mistake.
- A card that cannot be played is dimmed and says why. The server refuses it too.
- The areas of the page have fixed places. Only what has changed is redrawn.
- The own power is always in sight. A tap on it lists the characters of all players.
- The role is shown only while the button is held.
- A new question ignores taps for a moment, so that a double tap does not answer it too.
- The last drawn, taken or lost cards are named only to those who may know them. After a restart they are not named again.

### What the TV tells

- In the middle is what is going on, whom the game waits for and the last three things that happened.
  Market Day shows its cards there.
- Every player has the name of their character, and a few words about the power where there is room for it.
  With 7 players only the name fits, the phones explain the rest.
- When the game is over, the table stays with all roles and winners. OK or Back opens the seats for a new game.

## Saving

Saved after every finished action, not only when the game is left, because the stick can lose power.
Everything is saved: deck order, hands, roles, open decisions and seats of the phones.
It stays in the private storage of the app, backup is turned off as in Ludo.

## Code taken from Ludo

Copied 1:1 with tests. Only the changes below are expected. When something else has to change, add it here.

| Ludo                                    | Use                                                                                               | Changes                                                                                                                                                                                                                     |
| --------------------------------------- | ------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `remote/QrCode`, `QrCodeTest`           | 1:1                                                                                               | Package                                                                                                                                                                                                                     |
| `ui/PlayerName`                         | 1:1                                                                                               | Package. It has no test of its own in Ludo                                                                                                                                                                                  |
| `NameDialog`                            | 1:1                                                                                               | Not copied. Everybody types the name on their own phone                                                                                                                                                                     |
| `HttpRequest` in `PhoneServer`          | 1:1                                                                                               | Package, header `X-HiddenBadge`                                                                                                                                                                                             |
| `remote/PhoneServer`, `PhoneServerTest` | Socket, threads, waiting requests, checks of the address stay                                     | State for each phone instead of one, a version for each phone, number of the decision instead of the game version, seats and requests to move. Without `PieceColor`, `/color` and left and right. Port 8081 instead of 8080. One `onChange` instead of a callback for each action. `/act` sends an answer and says at once whether it was accepted |
| `remote/PhoneRoster`, `PhoneRosterTest` | Before the game                                                                                   | 7 players instead of `PLAYER_COUNTS`, no `REST`. During a game seats are locked and saved. Also has the names, the requests to move and a lock, because more threads use it                                                 |
| `remote/PhoneState`                     | Only `quote()`                                                                                    | The rest is written again as public and private views                                                                                                                                                                       |
| `res/raw/phone.html`                    | `request()`, `listen()`, id, `escape()`, waking up after unlocking, redrawing only changes, names | Own screens. Keys in the storage start with `hiddenbadge-`                                                                                                                                                                  |
| `ui/SoundPlayer`                        | Loading and playing                                                                               | Own sounds, always at the same speed                                                                                                                                                                                          |
| `ui/GameView`                           | Screensaver, drawing of the QR code, menu, text that fits, animation tick                         | Drawing of the table is new                                                                                                                                                                                                 |
| `ui/GameAnimation`                      | The idea: pure Kotlin, can be skipped                                                             | New content, only the queue and the times. What each event looks like is in `ui/Moment`                                                                                                                                        |
| `ui/GameSession`                        | The idea of menus                                                                                 | New content, setup is for 4 to 7 players, no colors                                                                                                                                                                         |
| `MainActivity`                          | Starting and stopping the server, Back, lifecycle                                                 | Every result goes to one phone. Phones are always on, without a setting. Looks every 5 seconds for phones that went away                                                                                                    |
| `GameStorage`, `rules/SavedGame`        | The idea: text in `SharedPreferences`, damaged data are ignored                                   | New content                                                                                                                                                                                                                 |
| Gradle files, wrapper, manifest, themes | 1:1                                                                                               | Names, package, icon, banner                                                                                                                                                                                                                                                          |

Reasons that are easy to forget:

- Ludo may run on the same address. With the same port the browser would share its storage with
  this game and a page of Ludo left open would ask this game, hence the other port, keys and header.
- If port 8081 is taken, Ludo's server picks a random one. Then the phones have to be moved as above.
- Ludo keeps the roster only in memory. Here it must survive a restart.

## Phases

Small ones. After each one stop and tell Mirek what to try.

### Phase 0: plan

- [x] Ludo read, rules checked, name picked
- [x] This plan, `CLAUDE.md`, pictures of the TV and the phone in `docs/`
- [x] Questions answered by Mirek: no time limit for thinking, and a player who has to leave is out with the role shown

### Phase 1: rules without characters

- [x] Gradle project copied from Ludo, empty screen on the TV
- [x] Deck, setup, turn, distance and equipment
- [x] Open decisions: Dodge, Crossfire, Ambush, Duel, Market Day, last life
- [x] Being out, rewards, end of the game, saving as text
- [x] Public and private views with tests that nothing leaks
- [x] Thousands of random games played in a test: each ends, and always has 80 cards

**Check:** tests pass, the app starts with an empty table.

### Phase 2: phones with a private state

- [x] Server, roster, QR code and page copied and changed
- [x] Seats, names, ready, start with 4 to 7 phones
- [x] Each phone shows its own hand and role, the TV shows public things in plain boxes
- [x] Return after locking, reloading and restarting the game, moving to another phone
- [x] Tests of the real answers of the server: no foreign card, role or id for any phone

**Check:** four phones, each sees only its own cards. Lock one, reload one, move one.

### Phase 3: playable

- [x] Playing cards and answering on the phone, explained cards and refusals
- [x] The table on the TV: turn, lives, equipment, distance, piles, what happens, winners
- [x] Pause, a player who leaves, screensaver
- [x] Saved after every action

**Check:** a whole game of 4 and one of 7 without characters, with a restart in the middle.

### Phase 4: characters, first half

- [x] Quinn, Sorrel, Finn, Marigold, Tilly, Ezra, Bellamy, Crow, Penny: no new questions in the middle of others' turns

**Check:** a game where every power was used.

### Phase 5: characters, second half

- [x] Dale, Vesper, Tobias, Hattie, Greta, Avery, Callahan
- [x] Simulated games show no character that wins far more or less often than others

**Check:** the same again, with the new ones.

### Phase 6: look and sounds

- [x] Short animations: everything that happens is shown one by one, a button skips them
- [x] Own sounds with a mute option
- [ ] Own pictures of cards, characters and the table, icon, banner
- [ ] Tried on the stick when Mirek asks, drawing is fast enough with 7 players

**Check:** readable from the couch, a neighbor cannot read a phone easily.

### Phase 7: shared module

Only when the game is playable and it is clear what both games really share.

- [ ] Module in the root of the repo with the common code and its tests
- [ ] Copies in both games replaced by it
- [ ] Tests and builds of both games pass, Ludo behaves the same, tried with phones

**Check:** one game of each.

## Not doing

Online play, accounts, AI opponents, expansions, fewer than 4 players, store release.
