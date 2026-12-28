// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Only seeds and keys that are published in the Bitcoin standards. Never use them for money. */
object PublishedKeys {
    /** The words "abandon" (11 times) and "about", used in BIP49, BIP84 and BIP86. No passphrase. */
    val ABANDON_SEED = hex(
        "5eb00bbddcf069084889a8ab9155568165f5c453ccb85e70811aaed6f6da5fc1" +
            "9a5ac40b389cd370d086206dec8aa6c43daea6690f20ad3d8d48b2d2ce9e38e4",
    )

    /** From BIP84, as a zpub. */
    const val BIP84_ZPUB =
        "zpub6rFR7y4Q2AijBEqTUquhVz398htDFrtymD9xYYfG1m4wAcvPhXNfE3EfH1r1ADqtfSdVCToUG868RvUUkgDKf31mGDtKsAYz2oz2AGutZYs"

    /** From BIP49, as a testnet upub at m/49'/1'/0'. */
    const val BIP49_UPUB =
        "upub5EFU65HtV5TeiSHmZZm7FUffBGy8UKeqp7vw43jYbvZPpoVsgU93oac7Wk3u6moKegAEWtGNF8DehrnHtv21XXEMYRUocHqguyjknFHYfgY"

    /** From BIP86. */
    const val BIP86_XPUB =
        "xpub6BgBgsespWvERF3LHQu6CnqdvfEvtMcQjYrcRzx53QJjSxarj2afYWcLteoGVky7D3UKDP9QyrLprQ3VCECoY49yfdDEHGCtMMj92pReUsQ"

    /**
     * What Miftah21 must export for [ABANDON_SEED]. Calculated with a separate program that also gives
     * the published keys above. Sparrow 2.5.7, Sparrow's newest code of December 2026 and Bitcoin Keeper
     * 2.5.13 were checked to read these exact texts without changing anything.
     */
    val EXPECTED_TEXTS = mapOf(
        ExportChoice(WalletType.SINGLE_NATIVE_SEGWIT) to
            "[73c5da0a/84'/0'/0']" +
            "xpub6CatWdiZiodmUeTDp8LT5or8nmbKNcuyvz7WyksVFkKB4RHwCD3XyuvPEbvqAQY3rAPshWcMLoP2fMFMKHPJ4ZeZXYVUhLv1VMrjPC7PW6V",
        ExportChoice(WalletType.SINGLE_NESTED_SEGWIT) to
            "[73c5da0a/49'/0'/0']" +
            "xpub6C6nQwHaWbSrzs5tZ1q7m5R9cPK9eYpNMFesiXsYrgc1P8bvLLAet9JfHjYXKjToD8cBRswJXXbbFpXgwsswVPAZzKMa1jUp2kVkGVUaJa7",
        ExportChoice(WalletType.SINGLE_LEGACY) to
            "[73c5da0a/44'/0'/0']" +
            "xpub6BosfCnifzxcFwrSzQiqu2DBVTshkCXacvNsWGYJVVhhawA7d4R5WSWGFNbi8Aw6ZRc1brxMyWMzG3DSSSSoekkudhUd9yLb6qx39T9nMdj",
        ExportChoice(WalletType.MULTISIG_NATIVE_SEGWIT) to
            "[73c5da0a/48'/0'/0'/2']" +
            "xpub6DkFAXWQ2dHxq2vatrt9qyA3bXYU4ToWQwCHbf5XB2mSTexcHZCeKS1VZYcPoBd5X8yVcbXFHJR9R8UCVpt82VX1VhR28mCyxUFL4r6KFrf",
        ExportChoice(WalletType.MULTISIG_NESTED_SEGWIT) to
            "[73c5da0a/48'/0'/0'/1']" +
            "xpub6DkFAXWQ2dHxnMKoSBogHrw1rgNJKR4umdbnNVNTYeCGcduxWnNUHgGptqEQWPKRmeW4Zn4FHSbLMBKEWYaMDYu47Ytg6DdFnPNt8hwn5mE",
        ExportChoice(WalletType.SINGLE_NATIVE_SEGWIT, account = 5) to
            "[73c5da0a/84'/0'/5']" +
            "xpub6CatWdiZiodmi94iSQ7b9Mk6pe7hw1vyNnVizhwVTxm9xQkvqu5CqJiDZaNMpHdMGT755zCmX2xyqra4f5xbBRHFgZhYnpqgDpW8yydJrH9",
    )

    class Bip32(val seed: ByteArray, val path: String, val xpub: String)

    /** Every key of the BIP32 test vectors, except the master keys. */
    val BIP32 = listOf(
        Bip32(
            SEED_1, "m/0'",
            "xpub68Gmy5EdvgibQVfPdqkBBCHxA5htiqg55crXYuXoQRKfDBFA1WEjWgP6LHhwBZeNK1VTsfTFUHCdrfp1bgwQ9xv5ski8PX9rL2dZXvgGDnw",
        ),
        Bip32(
            SEED_1, "m/0'/1",
            "xpub6ASuArnXKPbfEwhqN6e3mwBcDTgzisQN1wXN9BJcM47sSikHjJf3UFHKkNAWbWMiGj7Wf5uMash7SyYq527Hqck2AxYysAA7xmALppuCkwQ",
        ),
        Bip32(
            SEED_1, "m/0'/1/2'",
            "xpub6D4BDPcP2GT577Vvch3R8wDkScZWzQzMMUm3PWbmWvVJrZwQY4VUNgqFJPMM3No2dFDFGTsxxpG5uJh7n7epu4trkrX7x7DogT5Uv6fcLW5",
        ),
        Bip32(
            SEED_1, "m/0'/1/2'/2",
            "xpub6FHa3pjLCk84BayeJxFW2SP4XRrFd1JYnxeLeU8EqN3vDfZmbqBqaGJAyiLjTAwm6ZLRQUMv1ZACTj37sR62cfN7fe5JnJ7dh8zL4fiyLHV",
        ),
        Bip32(
            SEED_1, "m/0'/1/2'/2/1000000000",
            "xpub6H1LXWLaKsWFhvm6RVpEL9P4KfRZSW7abD2ttkWP3SSQvnyA8FSVqNTEcYFgJS2UaFcxupHiYkro49S8yGasTvXEYBVPamhGW6cFJodrTHy",
        ),
        Bip32(
            SEED_2, "m/0",
            "xpub69H7F5d8KSRgmmdJg2KhpAK8SR3DjMwAdkxj3ZuxV27CprR9LgpeyGmXUbC6wb7ERfvrnKZjXoUmmDznezpbZb7ap6r1D3tgFxHmwMkQTPH",
        ),
        Bip32(
            SEED_2, "m/0/2147483647'",
            "xpub6ASAVgeehLbnwdqV6UKMHVzgqAG8Gr6riv3Fxxpj8ksbH9ebxaEyBLZ85ySDhKiLDBrQSARLq1uNRts8RuJiHjaDMBU4Zn9h8LZNnBC5y4a",
        ),
        Bip32(
            SEED_2, "m/0/2147483647'/1",
            "xpub6DF8uhdarytz3FWdA8TvFSvvAh8dP3283MY7p2V4SeE2wyWmG5mg5EwVvmdMVCQcoNJxGoWaU9DCWh89LojfZ537wTfunKau47EL2dhHKon",
        ),
        Bip32(
            SEED_2, "m/0/2147483647'/1/2147483646'",
            "xpub6ERApfZwUNrhLCkDtcHTcxd75RbzS1ed54G1LkBUHQVHQKqhMkhgbmJbZRkrgZw4koxb5JaHWkY4ALHY2grBGRjaDMzQLcgJvLJuZZvRcEL",
        ),
        Bip32(
            SEED_2, "m/0/2147483647'/1/2147483646'/2",
            "xpub6FnCn6nSzZAw5Tw7cgR9bi15UV96gLZhjDstkXXxvCLsUXBGXPdSnLFbdpq8p9HmGsApME5hQTZ3emM2rnY5agb9rXpVGyy3bdW6EEgAtqt",
        ),
        Bip32(
            SEED_3, "m/0'",
            "xpub68NZiKmJWnxxS6aaHmn81bvJeTESw724CRDs6HbuccFQN9Ku14VQrADWgqbhhTHBaohPX4CjNLf9fq9MYo6oDaPPLPxSb7gwQN3ih19Zm4Y",
        ),
        Bip32(
            SEED_4, "m/0'",
            "xpub69AUMk3qDBi3uW1sXgjCmVjJ2G6WQoYSnNHyzkmdCHEhSZ4tBok37xfFEqHd2AddP56Tqp4o56AePAgCjYdvpW2PU2jbUPFKsav5ut6Ch1m",
        ),
        Bip32(
            SEED_4, "m/0'/1'",
            "xpub6BJA1jSqiukeaesWfxe6sNK9CCGaujFFSJLomWHprUL9DePQ4JDkM5d88n49sMGJxrhpjazuXYWdMf17C9T5XnxkopaeS7jGk1GyyVziaMt",
        ),
    )

    fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

private val SEED_1 = PublishedKeys.hex(
    "000102030405060708090a0b0c0d0e0f",
)
private val SEED_2 = PublishedKeys.hex(
    "fffcf9f6f3f0edeae7e4e1dedbd8d5d2cfccc9c6c3c0bdbab7b4b1aeaba8a5a2" +
        "9f9c999693908d8a8784817e7b7875726f6c696663605d5a5754514e4b484542",
)
private val SEED_3 = PublishedKeys.hex(
    "4b381541583be4423346c643850da4b320e46a87ae3d2a4e6da11eba819cd4ac" +
        "ba45d239319ac14f863b8d5ab5a0d0c64d2e8a1e7d1457df2e5a3c51c73235be",
)
private val SEED_4 = PublishedKeys.hex(
    "3ddd5602285899a946114506157c7997e5444528f3003f6134712147db19b678",
)
