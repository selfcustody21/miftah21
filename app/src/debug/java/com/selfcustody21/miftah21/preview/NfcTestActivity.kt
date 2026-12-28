// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import com.selfcustody21.miftah21.MainActivity
import com.selfcustody21.miftah21.nfc.NfcPhone
import com.selfcustody21.miftah21.settings.BetaNotice

/** The real app with a made-up NFC chip, because an emulator has none. Debug builds only. */
class NfcTestActivity : MainActivity() {
    override fun mustShowNotice(version: String, notice: BetaNotice) = false

    override fun nfcPhone(): NfcPhone = phone ?: super.nfcPhone()

    companion object {
        var phone: NfcPhone? = null
    }
}
