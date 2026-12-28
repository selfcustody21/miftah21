# Miftah21 0.1.0-beta.1

**Draft. Not published yet.**

> **This is a beta version. Use small amounts only, and keep your seed backup.**

The first public beta of Miftah21, an offline Android app for Satochip cards. Independent app, not made by Satochip.

**What you can do:** set up a card, import a seed, export your public key (xpub) for a wallet app, verify an address, sign payments by QR code (single wallet or
multisig vault), save vaults, change or unlock the PIN, name the card, remove the seed, and reset the card.

**Tested on real cards by one person,** with BlueWallet (single wallet) and Nunchuk (vault):

| Satochip applet | Chip | Test versions | Signed app |
|---|---|---|---|
| 0.12-0.5 | J3R180 | tested | not tested |
| 0.16-0.2 | J3H145 | tested | a practice version, version code 7 |

After that practice version, the screens for the PUK and the passphrase and the look of the text boxes changed. These changes were tested only on a
computer and in an emulator.

**Not tested on a real card:** unlocking a PIN with applet 0.15 or older, signing with a saved vault or without the vault, applet 0.13 to 0.15, Remove seed, saved vaults, verifying an address of a single wallet, and signing
with Sparrow and Bitcoin Keeper.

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
