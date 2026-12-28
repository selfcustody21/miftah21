// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

enum class CameraState {
    READY,

    /** The user has not allowed it. */
    NOT_ALLOWED,
    MISSING,

    /** Another app uses it, or it does not start. */
    BROKEN,
}
