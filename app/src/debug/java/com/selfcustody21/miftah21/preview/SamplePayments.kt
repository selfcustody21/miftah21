// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.ApprovalResult
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.SignedPayment
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.flow.Review
import java.util.Base64

/** Made-up payments of the published test wallets "abandon ... about" and BIP32. None of this money exists. */
class SamplePayment(psbt: String, private val signatureTexts: String, wallet: SigningWallet, vaultName: String? = null) {
    val psbt: Psbt = (Psbt.parse(Base64.getDecoder().decode(psbt)) as PsbtResult.Valid).psbt
    val review: Review = run {
        val payment = (PaymentCheck.check(this.psbt, wallet, FINGERPRINT) as PaymentResult.Valid).payment
        Review((Approval.of(payment, FINGERPRINT) as ApprovalResult.Valid).approval, FINGERPRINT, vaultName)
    }

    /** What a card with this wallet gives for [review]. */
    val signatures: List<ByteArray> get() = signatureTexts.split(",").map(Base64.getDecoder()::decode)

    val signed: SignedPayment get() = review.approval.finish(signatures)!!

    companion object {
        private const val FINGERPRINT = "73c5da0a"
        private val single = WalletType.SINGLE_NATIVE_SEGWIT.let {
            SigningWallet.of(it, WalletKey.of(FINGERPRINT, it.path(0), SINGLE_XPUB)!!)!!
        }

        val one = SamplePayment(ONE, ONE_SIGNATURES, single)
        val highFee = SamplePayment(HIGH_FEE, HIGH_FEE_SIGNATURES, single)
        val own = SamplePayment(OWN, OWN_SIGNATURES, single)

        /** Four addresses, one of another account, a data output, a far change address, and amounts without proof. */
        val many = SamplePayment(MANY, MANY_SIGNATURES, single)

        /** Exactly 1 sat for each vB, after signing. */
        val noChange = SamplePayment(NO_CHANGE, NO_CHANGE_SIGNATURES, single)

        /** Two receivers, two change addresses, and it has to wait until 2049. */
        val twoChanges = SamplePayment(TWO_CHANGES, TWO_CHANGES_SIGNATURES, single)

        /** The change goes to address number 5,000,000. */
        val far = SamplePayment(FAR, FAR_SIGNATURES, single)

        /** Two of the own addresses have a very high number. */
        val farTwo = SamplePayment(FAR_TWO, FAR_TWO_SIGNATURES, single)

        fun farInVault(vault: Vault) = SamplePayment(FAR_VAULT, FAR_VAULT_SIGNATURES, SigningWallet.of(vault), "Family")

        fun ofVault(vault: Vault) = SamplePayment(VAULT, VAULT_SIGNATURES, SigningWallet.of(vault), "Family")

        fun ofUnknownVault() = SamplePayment(VAULT, VAULT_SIGNATURES, SigningWallet.NO_VAULT)

        /** The other signer was first. */
        fun ofVaultLast(vault: Vault) = SamplePayment(VAULT_SECOND, VAULT_SECOND_SIGNATURES, SigningWallet.of(vault), "Family")
    }
}

private const val ONE =
    "cHNidP8BAHECAAAAAQvR/Ipelai34AJU2U1xCjDlS1j/vFS19GZTBOoUnaDgAQAAAAD9////AoAaBgAAAAAAFgAUdR526BmRltRUlBxF" +
        "0bOjI/FDO9ap9gwAAAAAABYAFJn79N60H+Eq1Dhq3pVjrViWiYqoAAAAAAABAR/QEhMAAAAAABYAFNl8wAkSLGrJ9AWFIknYiStQN9B9" +
        "IgYDmVE3yOs7IjyQQlnptXGok5oOyZsHF2hMOTZAfKhTjBsYc8XaClQAAIAAAACAAAAAgAAAAAAEAAAAAAAiAgKbqNSxNGatj3jNEgj2" +
        "ACPuVo6Uo/48P/SkzNvFugYn+hhzxdoKVAAAgAAAAIAAAACAAQAAAAIAAAAA"

private const val ONE_SIGNATURES =
    "MEUCIQCzaUTr+XbLx4oBEyFsakom+TSjCdVYmIhrbOXgmIaNQwIgZwVkejRU1f4By9Wg+ypH5KJa92oZzYPxLzc/YPLlPno="

private const val HIGH_FEE =
    "cHNidP8BAHECAAAAAQvR/Ipelai34AJU2U1xCjDlS1j/vFS19GZTBOoUnaDgAQAAAAD9////AoAaBgAAAAAAFgAUdR526BmRltRUlBxF" +
        "0bOjI/FDO9bAmAsAAAAAABYAFJn79N60H+Eq1Dhq3pVjrViWiYqoAAAAAAABAR/QEhMAAAAAABYAFNl8wAkSLGrJ9AWFIknYiStQN9B9" +
        "IgYDmVE3yOs7IjyQQlnptXGok5oOyZsHF2hMOTZAfKhTjBsYc8XaClQAAIAAAACAAAAAgAAAAAAEAAAAAAAiAgKbqNSxNGatj3jNEgj2" +
        "ACPuVo6Uo/48P/SkzNvFugYn+hhzxdoKVAAAgAAAAIAAAACAAQAAAAIAAAAA"

private const val HIGH_FEE_SIGNATURES =
    "MEQCIEx2NOnqW6YyM1lvskloWCDrYMB3pC+gT0DeweYIpkUNAiBMlQ+t/Fk+ulOnaSBr9qMkuCFYndqD9NuIMaET/2lLGw=="

private const val OWN =
    "cHNidP8BAFICAAAAAQvR/Ipelai34AJU2U1xCjDlS1j/vFS19GZTBOoUnaDgAQAAAAD9////ASkREwAAAAAAFgAUuZAt225g/uZ9M6gz" +
        "T3zKA1KDhuQAAAAAAAEBH9ASEwAAAAAAFgAU2XzACRIsasn0BYUiSdiJK1A30H0iBgOZUTfI6zsiPJBCWem1caiTmg7JmwcXaEw5NkB8" +
        "qFOMGxhzxdoKVAAAgAAAAIAAAACAAAAAAAQAAAAAIgICdc7sEUEKyNcwrND5nlClMOHCixz4kTPsX3mPtnW93I4Yc8XaClQAAIAAAACA" +
        "AAAAgAAAAAAHAAAAAA=="

private const val OWN_SIGNATURES =
    "MEQCIGMlD7vdtI8TT87moVx+LsNj+BgdyuMArnTbqRO08hW1AiBFRCVTBk04wz3ddzxUdvosAsOePs6Jz5MxShlZDgJBcA=="

private const val MANY =
    "cHNidP8BAP1LAQIAAAADD7f/rtjYwhxTnZe+N3PEty4nSidh+siHaPB10uGSQW4BAAAAAP3///8EIqwqfrwHiStaya0rgftz9JPS9jwH" +
        "SfUJlOzde6uABwIAAAAA/f///+P+NB/V2Njk9V2tRrWg7N8VBDJ2BAVg0cwMkNQi2YvfAQAAAAD9////BtIClkkAAAAAIlEgeb5mfvnc" +
        "u6xVoGKVzocLBwKb/NstzijZWfKBWxb4F5hAS0wAAAAAABYAFLIAXMyBY9m/JNtJmnIkRaMXDjrbCFIAAAAAAAAiACAYYxQ8FMUWaAS9" +
        "GSAzVtoTbJhWeM1NJ6G4xjKWBJAyYkBCDwAAAAAAGXapFHUedugZkZbUVJQcRdGzoyPxQzvWiKwAAAAAAAAAAAdqBWhlbGxvjstFMwAA" +
        "AAAWABQll1NpZ4faY4jL22Lyf9uGcLHsfaC7DQAAAQEfAHUrfQAAAAAWABTAzrzWw9PKjHXcXsYuvlUzDvkQ4iIGAzDVT9DdQgpuX402" +
        "JPXzSCyuNQ951fB1O/W+75wtka88GHPF2gpUAACAAAAAgAAAAIAAAAAAAAAAAAABAR8wdQAAAAAAABYAFEIn2DTxqulSc/DIdJX0/wyz" +
        "ZlRSIgYD3Pcd9xx1Wzr0b36EtBguYpHOxajGMPd1Y4pznaKa3LYYc8XaClQAAIAAAACAAAAAgAEAAAABAAAAAAEBHyjbCwAAAAAAFgAU" +
        "mEQgSFlZ0Noj5/6QK/MVgUzHtksiBgKErg775cs1skA21I1J08VahPp1VSvRYvw6KlXimX3UWRhzxdoKVAAAgAAAAIAAAACAAAAAAAUA" +
        "AAAAACICAxo6Uw4gW3F3rBCnQ6mHTxn1Lox9pFyq0/vblJ2CuwjHGHPF2gpUAACAAAAAgAEAAIAAAAAAAwAAAAAAAAAiAgO9AwBGkO+W" +
        "bphSqtQ63fjRvv7NQmHVHZukmIft7TxSXxhzxdoKVAAAgAAAAIAAAACAAQAAAJDQAwAA"

private const val MANY_SIGNATURES =
    "MEUCIQCvSwIUXbaVJ55HyHHC1KFzJHS6F+PK86t9LvfhU+arPQIgMYl36ZK154GnBQlGafTqpbUBAx1LM+UuH18W2lhQCWY=,MEQCIFz" +
        "WkfJsXZOYfpufp+AydAlGrzhPTg7SXJzqNbpsvzruAiB0wtl7sSeIWFhTNmZ1Ju2edMSOJ4rg4Jl7MebBZ6jYPA==,MEUCIQC9xJULmM" +
        "fr3dy0NpUknFp/DdFy3H5ivjhJxECuj0w11wIgazNTIa9udp195f4/pCuo/ga4Y0s39VI3yLs2ivpI/dc="

private const val VAULT =
    "cHNidP8BAKYCAAAAAtJRyGoMeBADtvV76ergsNhSTWWFvfCqSYA7djVsgmkOAQAAAAD9////jez3EWqz/3lkONCNs3cfXroxfbIi1VCB" +
        "LIgoZuKu8mcCAAAAAP3///8CIKEHAAAAAAAWABR1HnboGZGW1FSUHEXRs6Mj8UM71khHBwAAAAAAIgAgbAAwWholXLaYSnC9azC7iXby" +
        "9feYRrQzjH+Kco5UWcQAAAAAAAEBK6C7DQAAAAAAIgAg1mZGEKPxau1g+NB7+BG7tYdod0eVdhHv7pTn2f/ChDsBBWlSIQIRWymltMLm" +
        "SLuvwQBG3wDoMRcQlj79Fah1NMZw3Q6w+iEDkxPICphGAQSk6avIbx9z0fqYLssxciadkXQV5q7uJnUhA9wZU8J1bHxY1PSMobu6dn9B" +
        "T9I2v01mK2dyGsYmxRTgU64iBgPcGVPCdWx8WNT0jKG7unZ/QU/SNr9NZitnchrGJsUU4BxzxdoKMAAAgAAAAIAAAACAAgAAgAAAAAAA" +
        "AAAAIgYDkxPICphGAQSk6avIbx9z0fqYLssxciadkXQV5q7uJnUcNEIZPjAAAIAAAACAAAAAgAIAAIAAAAAAAAAAACIGAhFbKaW0wuZI" +
        "u6/BAEbfAOgxFxCWPv0VqHU0xnDdDrD6HL0WvuUwAACAAAAAgAAAAIACAACAAAAAAAAAAAAAAQErgDgBAAAAAAAiACD507EfNWnyZPqo" +
        "UjxD7ByvYwRaQncaqahx5/xV835oHgEFaVIhAiXJwPegI7nbYqQBhc5vdOqGg62yGSWHtYqsJvR/fx63IQJRRcxo8R4DjOFCC09OgO90" +
        "eLIVpYDKZAtRKawnQd2NsCEDiBuYNGwLr2dkoBy746khPK9JIWM7Nv0AG1m6SzUs+UBTriIGAiXJwPegI7nbYqQBhc5vdOqGg62yGSWH" +
        "tYqsJvR/fx63HHPF2gowAACAAAAAgAAAAIACAACAAAAAAAMAAAAiBgOIG5g0bAuvZ2SgHLvjqSE8r0khYzs2/QAbWbpLNSz5QBw0Qhk+" +
        "MAAAgAAAAIAAAACAAgAAgAAAAAADAAAAIgYCUUXMaPEeA4zhQgtPToDvdHiyFaWAymQLUSmsJ0HdjbAcvRa+5TAAAIAAAACAAAAAgAIA" +
        "AIAAAAAAAwAAAAAAIgIDwCm4EZqjhxB09BkF32kR1sWU5sxkOZnbfxT8Wsl1aSIcc8XaCjAAAIAAAACAAAAAgAIAAIABAAAAAQAAACIC" +
        "A1hsOt4uxhI6sz+LYJ/dl8HOuxJ1kK4Jpo0qxixl/FTeHDRCGT4wAACAAAAAgAAAAIACAACAAQAAAAEAAAAiAgORc6Si/Zg3FtXTE2eV" +
        "Oph3h1THR6GpAPhk+1xQ+QLhRRy9Fr7lMAAAgAAAAIAAAACAAgAAgAEAAAABAAAAAA=="

private const val VAULT_SIGNATURES =
    "MEQCIA2eCOssS6vLZUHdZ7iisuG5F/B8fegnE0JxdUn43OIaAiBPqcLRtECksBco2EDNTpJU4wadiiEw5krMGxa+yJbtBg==,MEQCICX" +
        "k6xr80IvCbzk2ZuAvm1urkrguFXJHMmtSIhGaNFfMAiBd2lWSQNiS4nNgmWIsLxYp4P5fUqmi15gSjAs92iip0w=="

private const val VAULT_SECOND =
    "cHNidP8BAKYCAAAAAtJRyGoMeBADtvV76ergsNhSTWWFvfCqSYA7djVsgmkOAQAAAAD9////jez3EWqz/3lkONCNs3cfXroxfbIi1VCB" +
        "LIgoZuKu8mcCAAAAAP3///8CIKEHAAAAAAAWABR1HnboGZGW1FSUHEXRs6Mj8UM71khHBwAAAAAAIgAgbAAwWholXLaYSnC9azC7iXby" +
        "9feYRrQzjH+Kco5UWcQAAAAAAAEBK6C7DQAAAAAAIgAg1mZGEKPxau1g+NB7+BG7tYdod0eVdhHv7pTn2f/ChDsiAgOTE8gKmEYBBKTp" +
        "q8hvH3PR+pguyzFyJp2RdBXmru4mdUcwRAIgCF8IdqXvYEemfl9QQNaQdSxhhMtrAAV09Q06/PRTxZoCICxmc8u/4TKGdM5AaEquS+Gu" +
        "nE2w90hVjy3H5UQEaoBxAQEFaVIhAhFbKaW0wuZIu6/BAEbfAOgxFxCWPv0VqHU0xnDdDrD6IQOTE8gKmEYBBKTpq8hvH3PR+pguyzFy" +
        "Jp2RdBXmru4mdSED3BlTwnVsfFjU9Iyhu7p2f0FP0ja/TWYrZ3IaxibFFOBTriIGA9wZU8J1bHxY1PSMobu6dn9BT9I2v01mK2dyGsYm" +
        "xRTgHHPF2gowAACAAAAAgAAAAIACAACAAAAAAAAAAAAiBgOTE8gKmEYBBKTpq8hvH3PR+pguyzFyJp2RdBXmru4mdRw0Qhk+MAAAgAAA" +
        "AIAAAACAAgAAgAAAAAAAAAAAIgYCEVsppbTC5ki7r8EARt8A6DEXEJY+/RWodTTGcN0OsPocvRa+5TAAAIAAAACAAAAAgAIAAIAAAAAA" +
        "AAAAAAABASuAOAEAAAAAACIAIPnTsR81afJk+qhSPEPsHK9jBFpCdxqpqHHn/FXzfmgeIgIDiBuYNGwLr2dkoBy746khPK9JIWM7Nv0A" +
        "G1m6SzUs+UBHMEQCIB0PaaC2HWzzYKBGuj4mXO8OV4g9MQeoNaTI0vtQBZn/AiBzrcj1645ef49+5v+Ehqy9mgOXfEajJDIO8SapZP4t" +
        "PAEBBWlSIQIlycD3oCO522KkAYXOb3TqhoOtshklh7WKrCb0f38etyECUUXMaPEeA4zhQgtPToDvdHiyFaWAymQLUSmsJ0HdjbAhA4gb" +
        "mDRsC69nZKAcu+OpITyvSSFjOzb9ABtZuks1LPlAU64iBgIlycD3oCO522KkAYXOb3TqhoOtshklh7WKrCb0f38etxxzxdoKMAAAgAAA" +
        "AIAAAACAAgAAgAAAAAADAAAAIgYDiBuYNGwLr2dkoBy746khPK9JIWM7Nv0AG1m6SzUs+UAcNEIZPjAAAIAAAACAAAAAgAIAAIAAAAAA" +
        "AwAAACIGAlFFzGjxHgOM4UILT06A73R4shWlgMpkC1EprCdB3Y2wHL0WvuUwAACAAAAAgAAAAIACAACAAAAAAAMAAAAAACICA8ApuBGa" +
        "o4cQdPQZBd9pEdbFlObMZDmZ238U/FrJdWkiHHPF2gowAACAAAAAgAAAAIACAACAAQAAAAEAAAAiAgNYbDreLsYSOrM/i2Cf3ZfBzrsS" +
        "dZCuCaaNKsYsZfxU3hw0Qhk+MAAAgAAAAIAAAACAAgAAgAEAAAABAAAAIgIDkXOkov2YNxbV0xNnlTqYd4dUx0ehqQD4ZPtcUPkC4UUc" +
        "vRa+5TAAAIAAAACAAAAAgAIAAIABAAAAAQAAAAA="

private const val VAULT_SECOND_SIGNATURES =
    "MEQCIA2eCOssS6vLZUHdZ7iisuG5F/B8fegnE0JxdUn43OIaAiBPqcLRtECksBco2EDNTpJU4wadiiEw5krMGxa+yJbtBg==,MEQCICX" +
        "k6xr80IvCbzk2ZuAvm1urkrguFXJHMmtSIhGaNFfMAiBd2lWSQNiS4nNgmWIsLxYp4P5fUqmi15gSjAs92iip0w=="

private const val NO_CHANGE =
    "cHNidP8BAFICAAAAAWPcPPIOqvsET7VJTi7Kz59unBKBWrlVojI0qsQFuSzVAQAAAAD9////ATKGAQAAAAAAFgAUdR526BmRltRUlBxF" +
        "0bOjI/FDO9YAAAAAAAEBH6CGAQAAAAAAFgAU2XzACRIsasn0BYUiSdiJK1A30H0iBgOZUTfI6zsiPJBCWem1caiTmg7JmwcXaEw5NkB8" +
        "qFOMGxhzxdoKVAAAgAAAAIAAAACAAAAAAAQAAAAAAA=="

private const val NO_CHANGE_SIGNATURES =
    "MEUCIQDg/1QskPXjwkTEj/E02wMGa72o3+TaFQQGC4O8djO1pAIgdYx7FRGlSMoP8CKFnhUzGrTjhCvnpdqgBwgM7IVPWoY="

private const val TWO_CHANGES =
    "cHNidP8BANgCAAAAAlYz6alidGIb88N0vKFd0SsUKHynne85wAYa8I3kZIELAQAAAAD9////W2dONz+XIAyJ9XszG07SMWU2kWspGUKq" +
        "wHYBTpUK7GECAAAAAP3///8EgBoGAAAAAAAWABR1HnboGZGW1FSUHEXRs6Mj8UM71jBXBQAAAAAAFgAUmfv03rQf4SrUOGrelWOtWJaJ" +
        "iqhADQMAAAAAABYAFBERERERERERERERERERERERERERRGMIAAAAAAAWABRmmdy0ObZV8w4ge7Njtb6Yr8WVzwD5ApUAAQEfQEIPAAAA" +
        "AAAWABTZfMAJEixqyfQFhSJJ2IkrUDfQfSIGA5lRN8jrOyI8kEJZ6bVxqJOaDsmbBxdoTDk2QHyoU4wbGHPF2gpUAACAAAAAgAAAAIAA" +
        "AAAABAAAAAABAR8goQcAAAAAABYAFJhEIEhZWdDaI+f+kCvzFYFMx7ZLIgYChK4O++XLNbJANtSNSdPFWoT6dVUr0WL8OipV4pl91FkY" +
        "c8XaClQAAIAAAACAAAAAgAAAAAAFAAAAAAAiAgKbqNSxNGatj3jNEgj2ACPuVo6Uo/48P/SkzNvFugYn+hhzxdoKVAAAgAAAAIAAAACA" +
        "AQAAAAIAAAAAACICA9DSQ7ajF2+iD6lc1/sOjggpuD/CtSBTYz0IjBpLqR7fGHPF2gpUAACAAAAAgAAAAIABAAAAAwAAAAA="

private const val TWO_CHANGES_SIGNATURES =
    "MEQCIGCtOrLm+bk/HgZ4vbKZ7+T57UxDpZD/kMrATB7GYYzVAiAPWnqxqWw5vL1XLj722X1aNtOjsD0G7o7fhbQl7T2x0w==,MEQCICU" +
        "XO7l1+uG9ib5/H6XtnKfB+DZGm2Rd5pMx5DTw5b4zAiBZO4P9mPs4IM2IE9ZLzG2qVCJJS1q8myurdSJ7jviGDg=="

private const val FAR =
    "cHNidP8BAHECAAAAAQvR/Ipelai34AJU2U1xCjDlS1j/vFS19GZTBOoUnaDgAQAAAAD9////AoAaBgAAAAAAFgAUdR526BmRltRUlBxF" +
    "0bOjI/FDO9Zo9AwAAAAAABYAFJC/gJ6rBIQD7uI2LJZqCiWQixk3AAAAAAABAR/QEhMAAAAAABYAFNl8wAkSLGrJ9AWFIknYiStQN9B9" +
    "IgYDmVE3yOs7IjyQQlnptXGok5oOyZsHF2hMOTZAfKhTjBsYc8XaClQAAIAAAACAAAAAgAAAAAAEAAAAAAAiAgMlCSr3GN+3O3lg+YFh" +
    "f6V1Zo4Xk8cr2DNOmazE5TNSbRhzxdoKVAAAgAAAAIAAAACAAQAAAEBLTAAA"

private const val FAR_SIGNATURES =
    "MEQCIAOea3PYMDqNjKnLyLAoyjuASJXcNegWvU49QNNr/T9HAiAdMOhWs1IS9ihG5i32j/w6FUeypEnYJEISwXKuwn5pLg=="

private const val FAR_TWO =
    "cHNidP8BAJACAAAAAQvR/Ipelai34AJU2U1xCjDlS1j/vFS19GZTBOoUnaDgAQAAAAD9////A4AaBgAAAAAAFgAUdR526BmRltRUlBxF" +
    "0bOjI/FDO9YgoQcAAAAAABYAFJC/gJ6rBIQD7uI2LJZqCiWQixk3SFMFAAAAAAAWABTjw3M2ejUQeeSm6jI+rK2U+fwTAAAAAAAAAQEf" +
    "0BITAAAAAAAWABTZfMAJEixqyfQFhSJJ2IkrUDfQfSIGA5lRN8jrOyI8kEJZ6bVxqJOaDsmbBxdoTDk2QHyoU4wbGHPF2gpUAACAAAAA" +
    "gAAAAIAAAAAABAAAAAAAIgIDJQkq9xjftzt5YPmBYX+ldWaOF5PHK9gzTpmsxOUzUm0Yc8XaClQAAIAAAACAAAAAgAEAAABAS0wAACIC" +
    "A13TH7DmbXgVb3IsL3TXf//J6WqVra5h9E9iMmzSed+wGHPF2gpUAACAAAAAgAAAAIAAAAAAUKBuAAA="

private const val FAR_TWO_SIGNATURES =
    "MEQCIExrTfl/jr/WHgB0vvg7Hb+xlqUCfggmAllY8YdwVjG4AiBP17cmNnq07p800gwT4hQtaxjYmWGHewi4E9UGAJ1zIw=="

private const val FAR_VAULT =
    "cHNidP8BAH0CAAAAAdJRyGoMeBADtvV76ergsNhSTWWFvfCqSYA7djVsgmkOAQAAAAD9////AoAaBgAAAAAAFgAUdR526BmRltRUlBxF" +
    "0bOjI/FDO9Y4nQcAAAAAACIAIE0p4Ak2qN570mprNAvl6Fy89ncGeyTaVxBRR6pCugjKAAAAAAABASuguw0AAAAAACIAINZmRhCj8Wrt" +
    "YPjQe/gRu7WHaHdHlXYR7+6U59n/woQ7AQVpUiECEVsppbTC5ki7r8EARt8A6DEXEJY+/RWodTTGcN0OsPohA5MTyAqYRgEEpOmryG8f" +
    "c9H6mC7LMXImnZF0Feau7iZ1IQPcGVPCdWx8WNT0jKG7unZ/QU/SNr9NZitnchrGJsUU4FOuIgYD3BlTwnVsfFjU9Iyhu7p2f0FP0ja/" +
    "TWYrZ3IaxibFFOAcc8XaCjAAAIAAAACAAAAAgAIAAIAAAAAAAAAAACIGA5MTyAqYRgEEpOmryG8fc9H6mC7LMXImnZF0Feau7iZ1HDRC" +
    "GT4wAACAAAAAgAAAAIACAACAAAAAAAAAAAAiBgIRWymltMLmSLuvwQBG3wDoMRcQlj79Fah1NMZw3Q6w+hy9Fr7lMAAAgAAAAIAAAACA" +
    "AgAAgAAAAAAAAAAAAAAiAgO6n0+fUT0HHXtcw5/F1c1+oLqGlL9frc6NdrJp02Cw/xxzxdoKMAAAgAAAAIAAAACAAgAAgAEAAABAS0wA" +
    "IgIDc8SppTJHxCAfWcc3dcdnVv+555pgqbnpr6TTQqy3PvIcNEIZPjAAAIAAAACAAAAAgAIAAIABAAAAQEtMACICAgI0zdE0msk8RyPq" +
    "u0Dn9fhbv7ElYL7mDK4f/9XUzHJuHL0WvuUwAACAAAAAgAAAAIACAACAAQAAAEBLTAAA"

private const val FAR_VAULT_SIGNATURES =
    "MEUCIQCLTU9ICpcV8MTQ/vPL7ful7szLi6VQVhQj77SvaM+oGgIgZUG9JZ5k7ngBs6/L1cGApYYFl9EnEAuH9lP2D3+DYVk="
