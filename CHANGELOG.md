# Changes

Versions: `0.1.0-beta.1`, then `beta.2`, `beta.3` for fixes, `0.2.0-beta.1` for new features, later `1.0.0-rc.1` and `1.0.0`.
From `0.1.0-beta.1` on, the app ID and the signing key stay the same, so each version installs over the one before and keeps your
saved vaults.

## 0.1.0-beta.1

The first public beta.

- Set up a card, with an optional name
- Import a seed of 12 or 24 words, typed or from a QR code
- Export your public key (xpub) for a wallet app, verify an address, and sign payments by QR code, for single wallets and multisig vaults
- Save vaults on the phone, encrypted, if you want. Miftah21 finds the right one by itself
- QR codes: BC-UR (versions 1 and 2), BBQr, text in parts, and one QR code
- Change PIN, unlock PIN, card name, remove seed, factory reset
- Offline check of the card's certificate
- Light and dark mode
- License: GNU General Public License, version 3

What was tried with real cards is in [Tested cards](README.md#tested-cards).

Earlier test versions were called "Miftah" and had another app ID. Such a version stays on the phone as a second app, with its own
saved vaults. Scan and save your vaults in Miftah21 first. Then uninstall the old app.
