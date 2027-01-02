package en.hiddenbadge.ui

import en.hiddenbadge.R
import en.hiddenbadge.rules.Character

/** Resources with the name of a character and a few words about the power. The phones explain it in full. */
class CharacterLook(val name: Int, val power: Int)

val Character.look: CharacterLook
    get() = when (this) {
        Character.QUICKDRAW_QUINN -> CharacterLook(R.string.character_quickdraw_quinn, R.string.power_quickdraw_quinn)
        Character.SHADOW_SORREL -> CharacterLook(R.string.character_shadow_sorrel, R.string.power_shadow_sorrel)
        Character.FARSIGHT_FINN -> CharacterLook(R.string.character_farsight_finn, R.string.power_farsight_finn)
        Character.OLD_EZRA -> CharacterLook(R.string.character_old_ezra, R.string.power_old_ezra)
        Character.MAYOR_BELLAMY -> CharacterLook(R.string.character_mayor_bellamy, R.string.power_mayor_bellamy)
        Character.DOC_MARIGOLD -> CharacterLook(R.string.character_doc_marigold, R.string.power_doc_marigold)
        Character.TILLY_TUBBS -> CharacterLook(R.string.character_tilly_tubbs, R.string.power_tilly_tubbs)
        Character.PENNY_LEDGER -> CharacterLook(R.string.character_penny_ledger, R.string.power_penny_ledger)
        Character.CROW_ABERNATHY -> CharacterLook(R.string.character_crow_abernathy, R.string.power_crow_abernathy)
    }
