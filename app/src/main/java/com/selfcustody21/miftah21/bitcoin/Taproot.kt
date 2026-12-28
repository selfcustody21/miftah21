// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.card.AppletVersion

/** Why Taproot cannot be exported. */
enum class TaprootStatus {
    /** Below v0.14 the applet has no Taproot code at all. */
    CARD_CANNOT_SIGN,

    /**
     * v0.14 and v0.15 have a signing problem. v0.16 fixed it, but expects another command than wallet
     * apps send today. So it stays off until both sides work. The path and its tests are ready.
     */
    NOT_AVAILABLE_YET,
}

fun taprootStatus(version: AppletVersion): TaprootStatus =
    if (version.isAtLeast(0, 14)) TaprootStatus.NOT_AVAILABLE_YET else TaprootStatus.CARD_CANNOT_SIGN
