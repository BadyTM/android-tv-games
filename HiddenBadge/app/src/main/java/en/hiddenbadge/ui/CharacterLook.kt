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
        Character.SCRAP_HATTIE -> CharacterLook(R.string.character_scrap_hattie, R.string.power_scrap_hattie)
        Character.MADAME_VESPER -> CharacterLook(R.string.character_madame_vesper, R.string.power_madame_vesper)
        Character.DUCKING_DALE -> CharacterLook(R.string.character_ducking_dale, R.string.power_ducking_dale)
        Character.THORN_AVERY -> CharacterLook(R.string.character_thorn_avery, R.string.power_thorn_avery)
        Character.TWO_COIN_TOBIAS -> CharacterLook(R.string.character_two_coin_tobias, R.string.power_two_coin_tobias)
        Character.GRIT_CALLAHAN -> CharacterLook(R.string.character_grit_callahan, R.string.power_grit_callahan)
        Character.IRON_GRETA -> CharacterLook(R.string.character_iron_greta, R.string.power_iron_greta)
    }
