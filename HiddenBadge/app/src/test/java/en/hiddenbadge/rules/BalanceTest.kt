package en.hiddenbadge.rules

import en.hiddenbadge.rules.CardKind.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.LongAdder
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plays many games with simple but sensible players and compares how often each character wins.
 *
 * Roles win with different chances, so 1.0 means as often as the average of the same role in a game of
 * the same size. The numbers say how the characters do with this way of playing, not with people.
 */
class BalanceTest {
    private companion object {
        /** More games for measuring: set HIDDEN_BADGE_GAMES. Good to about 0.01 with 40 000. */
        val GAMES = System.getenv("HIDDEN_BADGE_GAMES")?.toInt() ?: 3000
        val ALLOWED = 0.7..1.35
    }

    private data class Seat(val players: Int, val role: Role, val character: Character)

    @Test
    fun `no character wins far more or less often than the others`() {
        val played = ConcurrentHashMap<Seat, LongAdder>()
        val won = ConcurrentHashMap<Seat, LongAdder>()
        PLAYER_COUNTS.flatMap { count -> (1..GAMES).map { count to it } }.parallelStream().forEach { (count, seed) ->
            val end = playGame(count, seed)
            for (player in end.players) {
                val seat = Seat(count, player.role, player.character!!)
                played.computeIfAbsent(seat) { LongAdder() }.increment()
                if (player.role.side == end.winner) won.computeIfAbsent(seat) { LongAdder() }.increment()
            }
        }
        fun Map<Seat, LongAdder>.count(isWanted: (Seat) -> Boolean) = filterKeys(isWanted).values.sumOf { it.sum() }.toDouble()
        val average = played.keys.map { it.players to it.role }.toSet().associateWith { (players, role) ->
            val isWanted = { seat: Seat -> seat.players == players && seat.role == role }
            won.count(isWanted) / played.count(isWanted)
        }
        fun rate(isWanted: (Seat) -> Boolean): Double {
            val expected = played.filterKeys(isWanted).entries.sumOf { (seat, games) -> games.sum() * average.getValue(seat.players to seat.role) }
            return won.count(isWanted) / expected
        }
        val rates = Character.entries.associateWith { character -> rate { it.character == character } }
        println("Average: " + average.entries.sortedBy { "${it.key}" }.joinToString { (key, value) -> "%s %.2f".format(key, value) })
        for ((character, rate) in rates.entries.sortedByDescending { it.value }) {
            val byRole = Role.entries.joinToString { role -> "$role %.2f".format(rate { it.character == character && it.role == role }) }
            println("%-16s %.2f   %s".format(character, rate, byRole))
        }
        for ((character, rate) in rates) assertTrue("$character wins $rate times the average", rate in ALLOWED)
    }

    private fun playGame(count: Int, seed: Int): GameState {
        val random = Random(seed)
        val rules = GameRules(RandomChance(random))
        var outcome = rules.newGame(count)
        // How often each player has attacked the Marshal, which is all that others know about roles.
        val hostility = IntArray(count)
        var actions = 0
        while (outcome.state.winner == null) {
            check(actions++ < 5000) { "Game $seed of $count does not end" }
            val state = outcome.state
            val asked = state.questions.single().player
            val patcher = state.alive.find { it != asked && Bot(rules, state, it, hostility, random).wantsToPatch() }
            val player = patcher ?: asked
            outcome = rules.act(state, player, state.numberFor(player), Bot(rules, state, player, hostility, random).choose())
            for (event in outcome.events) {
                if (event is GameEvent.Played && event.target == state.marshal && event.card.kind != PICKPOCKET) hostility[event.player]++
            }
        }
        return outcome.state
    }

    /** Knows only what its player does: the own cards and role, and public things of others. */
    private class Bot(
        private val rules: GameRules,
        private val state: GameState,
        private val player: Int,
        private val hostility: IntArray,
        private val random: Random,
    ) {
        private val me = state.players[player]
        private val actions = rules.legalActions(state, player)
        private val patches = actions.filterIsInstance<Action.ChooseTwo>().filter { state.questions.single() !is Question.DodgeShot }
        private val isDale = me.character == Character.DUCKING_DALE

        private fun worth(card: Card): Int = when (card.kind) {
            GOLD_SHIPMENT -> 9
            COLA, SUPPLY_CRATE, CROSSFIRE -> 8
            DODGE -> 8
            FIRE -> 6 - me.hand.count { it.kind == FIRE } / 3
            AMBUSH, PICKPOCKET, MARKET_DAY -> 7
            SABOTAGE, DUEL, HANDCUFFS, CAMPFIRE_STEW -> 6
            SKITTISH_HORSE, SPYGLASS, WATER_TROUGH -> if (me.has(card.kind)) 0 else 8
            BOMB -> 3
            else -> if (card.kind.reach!! > me.reach) 7 else 1
        }

        /** How much this player wants to hurt another one. Zero is never. */
        private fun anger(other: Int): Int {
            val isMarshal = other == state.marshal
            return when (me.role) {
                Role.BANDIT -> if (isMarshal) 20 else 2 + maxOf(0, 3 - hostility[other])
                Role.MARSHAL -> 2 + 4 * hostility[other]
                Role.RANGER -> if (isMarshal) 0 else 2 + 4 * hostility[other]
                // The Marshal has to be the last one.
                Role.DRIFTER -> if (state.alive.size == 2) 20 else if (isMarshal) 0 else 3 + 2 * hostility[other]
            }
        }

        private fun target(plays: List<Action.Play>): Action.Play? = plays.filter { anger(it.target!!) > 0 }
            .groupBy { it.target!! }.maxByOrNull { (other, _) -> 10 * anger(other) - state.players[other].lives + random.nextInt(10) }
            ?.value?.random(random)

        private fun cheapest() = patches.minByOrNull { worth(it.first) + worth(it.second) }

        fun wantsToPatch(): Boolean {
            val patch = cheapest() ?: return false
            return me.lives <= 2 && me.hand.size >= 3 || me.lives <= 3 && worth(patch.first) + worth(patch.second) <= 8
        }

        fun choose(): Action {
            val question = state.questions.find { it.player == player } ?: return cheapest()!!
            val cards = actions.filterIsInstance<Action.Choose>()
            return when (question) {
                is Question.PlayCards -> play()
                is Question.DiscardExtra -> cheapest() ?: cards.minBy { worth(it.card) }
                is Question.PutBack -> cards.minBy { worth(it.card) }
                is Question.TakeFromMarket -> cards.maxBy { worth(it.card) }
                is Question.PickFlip -> cards.maxBy { question.reason.isHelpedBy(it.card) }
                is Question.DrawFirst ->
                    cards.find { worth(it.card) >= 7 }
                        ?: actions.filterIsInstance<Action.DrawFrom>().maxByOrNull { anger(it.target) }?.takeIf { anger(it.target) > 0 }
                        ?: Action.Pass
                is Question.DodgeShot -> cards.minByOrNull { worth(it.card) } ?: actions.first()
                is Question.AnswerAmbush, is Question.AnswerDuel -> cards.minByOrNull { worth(it.card) } ?: Action.Pass
                is Question.SaveLife -> {
                    val cost = 1 - me.lives
                    val colas = if (state.alive.size > 2) me.hand.count { it.kind == COLA } else 0
                    when {
                        patches.isNotEmpty() && me.hand.size >= 2 * cost -> cheapest()!!
                        colas >= cost -> cards.first()
                        patches.isNotEmpty() && colas + (me.hand.size - colas) / 2 >= cost -> cards.first()
                        else -> Action.Pass
                    }
                }
            }
        }

        private fun play(): Action {
            val plays = actions.filterIsInstance<Action.Play>().groupBy { it.card.kind }
            fun any(vararg kinds: CardKind) = kinds.firstNotNullOfOrNull { plays[it]?.first() }
            fun aimed(kind: CardKind) = plays[kind]?.let(::target)
            val fires = me.hand.count { me.canUse(it, FIRE) }
            val isHurt = me.lives < me.maxLives
            any(SKITTISH_HORSE, SPYGLASS, WATER_TROUGH, GOLD_SHIPMENT, SUPPLY_CRATE, MARKET_DAY)?.let { return it }
            val weapon = plays.values.flatten().filter { it.card.kind.isWeapon && it.card.kind.reach!! > me.reach }
                .maxByOrNull { it.card.kind.reach!! }
            if (weapon != null && !me.has(TWIN_PISTOLS)) return weapon
            if (fires >= 2 && me.character != Character.QUICKDRAW_QUINN && !me.has(TWIN_PISTOLS) && aimed(FIRE) != null && me.reach <= 2) {
                any(TWIN_PISTOLS)?.let { return it }
            }
            if (isHurt && state.alive.size > 2) any(COLA)?.let { return it }
            if (isHurt) any(CAMPFIRE_STEW)?.let { return it }
            (aimed(PICKPOCKET) ?: aimed(SABOTAGE) ?: aimed(HANDCUFFS))?.let { return it }
            aimed(FIRE)?.let { return it }
            // Keeps one Dodge for defence.
            if (isDale && me.hand.count { it.kind == DODGE } >= 2) aimed(DODGE)?.let { return it }
            if (fires >= 2) aimed(DUEL)?.let { return it }
            val isMarshalWeak = me.role in listOf(Role.RANGER, Role.DRIFTER) && state.players[state.marshal].lives <= 1 && state.alive.size > 2
            if (!isMarshalWeak) any(CROSSFIRE, AMBUSH)?.let { return it }
            any(BOMB)?.let { return it }
            return if (wantsToPatch()) cheapest()!! else Action.Pass
        }
    }
}
