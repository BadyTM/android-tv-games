package en.hiddenbadge.ui

import en.hiddenbadge.R
import en.hiddenbadge.rules.CardKind

/** Resources with the name and the picture of a card. All weapons look the same. */
class CardLook(val name: Int, val icon: Int)

val CardKind.look: CardLook
    get() = when (this) {
        CardKind.FIRE -> CardLook(R.string.card_fire, R.drawable.icon_fire)
        CardKind.DODGE -> CardLook(R.string.card_dodge, R.drawable.icon_dodge)
        CardKind.COLA -> CardLook(R.string.card_cola, R.drawable.icon_cola)
        CardKind.CAMPFIRE_STEW -> CardLook(R.string.card_campfire_stew, R.drawable.icon_stew)
        CardKind.SUPPLY_CRATE -> CardLook(R.string.card_supply_crate, R.drawable.icon_crate)
        CardKind.GOLD_SHIPMENT -> CardLook(R.string.card_gold_shipment, R.drawable.icon_gold)
        CardKind.MARKET_DAY -> CardLook(R.string.card_market_day, R.drawable.icon_market)
        CardKind.PICKPOCKET -> CardLook(R.string.card_pickpocket, R.drawable.icon_pickpocket)
        CardKind.SABOTAGE -> CardLook(R.string.card_sabotage, R.drawable.icon_sabotage)
        CardKind.CROSSFIRE -> CardLook(R.string.card_crossfire, R.drawable.icon_crossfire)
        CardKind.AMBUSH -> CardLook(R.string.card_ambush, R.drawable.icon_ambush)
        CardKind.DUEL -> CardLook(R.string.card_duel, R.drawable.icon_duel)
        CardKind.TWIN_PISTOLS -> CardLook(R.string.card_twin_pistols, R.drawable.icon_weapon)
        CardKind.LONG_REVOLVER -> CardLook(R.string.card_long_revolver, R.drawable.icon_weapon)
        CardKind.SADDLE_RIFLE -> CardLook(R.string.card_saddle_rifle, R.drawable.icon_weapon)
        CardKind.HUNTING_RIFLE -> CardLook(R.string.card_hunting_rifle, R.drawable.icon_weapon)
        CardKind.BUFFALO_RIFLE -> CardLook(R.string.card_buffalo_rifle, R.drawable.icon_weapon)
        CardKind.SKITTISH_HORSE -> CardLook(R.string.card_skittish_horse, R.drawable.icon_horse)
        CardKind.SPYGLASS -> CardLook(R.string.card_spyglass, R.drawable.icon_spyglass)
        CardKind.WATER_TROUGH -> CardLook(R.string.card_water_trough, R.drawable.icon_trough)
        CardKind.HANDCUFFS -> CardLook(R.string.card_handcuffs, R.drawable.icon_handcuffs)
        CardKind.BOMB -> CardLook(R.string.card_bomb, R.drawable.icon_bomb)
    }
