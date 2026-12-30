# Miftah21 0.1.0-beta.1

> **This is a beta version. Use small amounts only, and keep your seed backup.**

The first public beta of Miftah21, an offline Android app for Satochip cards. Independent app, not made by Satochip.

**What you can do:** set up a card, import a seed, export your public key (xpub) for a wallet app, verify an address, sign payments by QR code (single wallet or
multisig vault), save vaults, change or unlock the PIN, name the card, remove the seed, and reset the card.

**Available now for Android.** An iPhone version is planned for the future.

**Test versions were tried on real cards by one person,** with BlueWallet (single wallet) and Nunchuk (vault). Early test versions worked with applet 0.12-0.5. The
test versions with version codes 7 and 8 worked with applet 0.16-0.2 on the chips J3R180 and J3H145. Parts of the app were changed
after them. Version code 10 worked with applet 0.16-0.2 on the chip J3H145. The published version has version code 12. Compared with version code 10, only
two short texts about the card's maker were added. The table "Tested cards" is in `README.md`. More tests may
follow. Tell us if you tested another card.

**Not tested with a real card:** applet 0.13, 0.14 and 0.15, unlock PIN with applet 0.15 or older, and signing with the real Sparrow and Bitcoin
Keeper apps.

**There was no independent security audit.** This is a beta. Use it only with small amounts.

**Good to know**

- You need Android 8 or newer with NFC, and applet 0.12 or newer.
- To sign, the wallet app must be on another phone or computer.
- Factory reset needs one tap on 0.16 cards, and five taps on older ones.
- Taproot, 2FA and PSBT version 2 are not supported.
- Miftah21 reads and shows several QR types: BC-UR (versions 1 and 2), BBQr, text in parts, and one QR code. Only BC-UR version 2 was
  tried with real wallet apps.
- If you had an earlier test version, called "Miftah", it stays as a second app. Save your vaults in Miftah21 first, then uninstall it.

**Check the download** before you install it. The steps are in `docs/TESTING.md`.

| | |
|---|---|
| File | `Miftah21-v0.1.0-beta.1.apk` |
| SHA-256 of the file | in `SHA256SUMS.txt`, signed in `SHA256SUMS.txt.asc` |
| SHA-256 of the app's certificate | `80ab43d5bf1281bd93d1632784800ece879b11f0d00ca5eb9310b2ed1eb40592` |
| PGP key of SelfCustody21 | `3971 B8B0 D730 22C6 7B7F C12F 7F8A 269C EEE7 512C` |

**License:** GNU General Public License, version 3 (`GPL-3.0-only`). The source code of this version is in this repository, at the tag
`v0.1.0-beta.1`. There is no warranty.

**Found a problem?** Open an issue. Never post a PIN, PUK, seed, passphrase, xpub, full address, or photos that show them. Security
problems go to the private contact in `SECURITY.md`.
