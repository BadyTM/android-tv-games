package en.hiddenbadge.rules

import kotlin.random.Random

/** Everything random in the game. Injected so that tests can decide what happens. */
interface Chance {
    fun <T> shuffle(items: List<T>): List<T>

    /** A number from 0 until [count], used to take a random card from a hand. */
    fun pick(count: Int): Int
}

class RandomChance(private val random: Random = Random.Default) : Chance {
    override fun <T> shuffle(items: List<T>): List<T> = items.shuffled(random)
    override fun pick(count: Int): Int = random.nextInt(count)
}
