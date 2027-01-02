package en.hiddenbadge.rules

/**
 * Who a player plays for. Known to everybody, each one is in a game at most once.
 * What they can do is described in GAME_PLAN.md. The others from there come in phase 5.
 *
 * @property lives the Marshal has one more
 */
enum class Character(val lives: Int = 4) {
    QUICKDRAW_QUINN,
    SHADOW_SORREL(lives = 3),
    FARSIGHT_FINN,
    OLD_EZRA,
    MAYOR_BELLAMY,
    DOC_MARIGOLD,
    TILLY_TUBBS,
    PENNY_LEDGER,
    CROW_ABERNATHY,
}
