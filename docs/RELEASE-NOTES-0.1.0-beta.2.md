# Miftah21 0.1.0-beta.2

> **This is a beta version. Use small amounts only, and keep your seed backup.**

The second public beta of Miftah21, an offline Android app for Satochip cards.

**Independent project.** Miftah21 is made by SelfCustody21. It is not affiliated with Satochip, and not made or approved by them. The same is true for the wallet apps named here. All names belong to their owners. Miftah21 uses open-source code from the Satochip project, and we are thankful for it.

**What is new**

- **Fair to DIY cards:** a card without a certificate, or from a maker that Miftah21 does not know, gets only a quiet note. Before a seed goes in, Miftah21 asks once: "Do you know who made this card?" It also asks when it could not check the maker.
- **One clear red message** when the certificate does not match the card. After that, the card can only be unlocked, emptied and reset.
- **Less to see before the PIN** on the page "Your card".
- **Clearer pages** for "Amounts not proven" and "Unusual address", with a link that explains what they mean.
- **When the QR code of a signed payment is gone,** because the app was in the background, the start page says what to do.
- **Anyone can check the app file.** How to do it is in [`docs/REPRODUCIBLE-BUILD.md`](https://github.com/selfcustody21/miftah21/blob/main/docs/REPRODUCIBLE-BUILD.md).
- Bouncy Castle 1.87.

Thanks to @bastien-satochip for his review of beta.1 and the ideas behind these improvements.

**Update:** install it over 0.1.0-beta.1. Your saved vaults stay.

**What you can do:** set up a card, import a seed, export your public key (xpub) for a wallet app, verify an address, sign payments by QR code (single wallet or multisig vault), save vaults, change or unlock the PIN, name the card, remove the seed, and reset the card.

**Available now for Android.** An iPhone version is planned for the future.

**Tested cards:** version 0.1.0-beta.2 (version code 14) was tried with the card NXP JCOP3 J3H145, applet 0.16-0.2.

- **On one phone:** update from beta.1 with saved vaults, one single wallet payment and one vault payment, also with leaving the app while the QR code is shown.
- **On a Samsung Galaxy S10e with Android 9:** the app runs, the card is read, and the PIN works.
- **Not tried with a real card:** a red card, a card from another maker, a card that never finishes the check, and "Unusual address".

Earlier versions were tried on real cards by one person, with BlueWallet (single wallet) and Nunchuk (vault). The list "Tested cards" is in [`README.md`](https://github.com/selfcustody21/miftah21/blob/main/README.md). Tell us if you tested another card.

**Not tested with a real card:** applet 0.13, 0.14 and 0.15, unlock PIN with applet 0.15 or older, and signing with the real Sparrow and Bitcoin Keeper apps.

**Not independently audited.** This is a beta. Use it only with small amounts.

**Good to know**

- You need Android 8 or newer with NFC, and applet 0.12 or newer.
- To sign, the wallet app must be on another phone or computer.
- Factory reset needs one tap on 0.16 cards, and five taps on older ones.
- Taproot, 2FA and PSBT version 2 are not supported.
- Miftah21 reads and shows several QR types: BC-UR (versions 1 and 2), BBQr, text in parts, and one QR code. Only BC-UR version 2 was tried with real wallet apps.
- If you had an earlier test version, called "Miftah", it stays as a second app. Save your vaults in Miftah21 first, then uninstall it.

**Check the download** before you install it. The steps are in [`docs/TESTING.md`](https://github.com/selfcustody21/miftah21/blob/main/docs/TESTING.md).

- **File:** `Miftah21-v0.1.0-beta.2.apk`
- **SHA-256 of the file:** in `SHA256SUMS.txt`, signed in `SHA256SUMS.txt.asc`
- **SHA-256 of the app's certificate:** `80ab43d5bf1281bd93d1632784800ece879b11f0d00ca5eb9310b2ed1eb40592`
- **PGP key of SelfCustody21:** `3971 B8B0 D730 22C6 7B7F C12F 7F8A 269C EEE7 512C`

**License:** GNU General Public License, version 3 (`GPL-3.0-only`). The source code of this version is in this repository, at the tag `v0.1.0-beta.2`. There is no warranty.

**Found a problem?** Open an issue. Never post a PIN, PUK, seed, passphrase, xpub, full address, or photos that show them. Security problems go to the private contact in [`SECURITY.md`](https://github.com/selfcustody21/miftah21/blob/main/SECURITY.md).
