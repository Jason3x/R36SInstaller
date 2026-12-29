package com.jason3x.r36sinstaller.data

import com.jason3x.r36sinstaller.data.OsTarget.*

private val RK3326_SYSTEMS = listOf(ARKOS4CLONE, DARKOS4CLONE, DARKOSEN, ROCKNIX, ZYPEROS, ZENITH, PAPERPLANE, MUOS, ANDR36OID)

/**
 * The console the user has, so the Install tab only shows what can go on it.
 * Edit these lists to move a system from one family to another.
 */
enum class ConsoleFamily(val systems: List<OsTarget>, val treeFrog: Boolean) {
    /** Genuine R36S board (RK3326). */
    ORIGINAL(RK3326_SYSTEMS, false),
    /** Clones with an RK3326 chip. */
    CLONE(RK3326_SYSTEMS, false),
    /** Hichip MIPS clones: R36SX, SF3000 family, GB350. */
    MIPS(listOf(X7GAME), true),
    /** Everything. */
    ALL(OsTarget.entries.toList(), true),
}
