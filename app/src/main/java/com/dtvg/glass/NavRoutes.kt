package com.dtvg.glass

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * NavDisplay routes, KernelSU style. [Main] hosts the four pager tabs; [Search] and
 * [Theme] are the only subpages pushed on top of it. The player is deliberately not a
 * route: it replaces the whole shell and returns via AppState.playerReturnScreen.
 *
 * Only @Serializable (KernelSU also uses @Parcelize, but this project has no
 * parcelize plugin).
 */
@Serializable
sealed interface DtvRoute : NavKey {
    @Serializable
    data object Main : DtvRoute

    @Serializable
    data object Search : DtvRoute

    @Serializable
    data object Theme : DtvRoute

    @Serializable
    data object Credits : DtvRoute

    @Serializable
    data object Settings : DtvRoute
}
