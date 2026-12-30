// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import org.satochip.io.APDUCommand

/**
 * A command with a PIN, a PUK or a seed. The library asks for its bytes more than once and leaves these plain copies in
 * memory. This one remembers every copy that it gave, so they can be wiped after sending. It makes each one directly in its
 * final size, because a growing buffer would leave more copies behind. The caller still wipes [secret] itself.
 */
internal open class SecretCommand(cla: Int, ins: Int, p1: Int, p2: Int, private val secret: ByteArray) :
    APDUCommand(cla, ins, p1, p2, secret) {
    private val copies = mutableListOf<ByteArray>()

    override fun serialize(): ByteArray {
        val bytes = ByteArray(HEAD + secret.size)
        listOf(cla, ins, p1, p2, secret.size).forEachIndexed { at, number -> bytes[at] = number.toByte() }
        secret.copyInto(bytes, HEAD)
        return bytes.also { copies += it }
    }

    fun wipe() {
        copies.forEach { it.fill(0) }
        copies.clear()
    }

    private companion object {
        const val HEAD = 5
    }
}
