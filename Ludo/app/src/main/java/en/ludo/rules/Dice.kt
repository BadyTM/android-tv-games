package en.ludo.rules

import kotlin.random.Random

/** Source of rolls. Injected so that tests can decide what is rolled. */
fun interface Dice {
    fun roll(): Int
}

class RandomDice(private val random: Random = Random.Default) : Dice {
    override fun roll(): Int = random.nextInt(1, DIE_MAX + 1)
}
