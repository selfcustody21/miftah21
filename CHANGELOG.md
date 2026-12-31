# Changes

Versions: `0.1.0-beta.1`, then `beta.2`, `beta.3` for fixes, `0.2.0-beta.1` for new features, later `1.0.0-rc.1` and `1.0.0`.
From `0.1.0-beta.1` on, the app ID and the signing key stay the same, so each version installs over the one before and keeps your
saved vaults.

## 0.1.0-beta.2

Clearer pages. Nothing new to learn, and your saved vaults stay.

- **Fair to DIY cards:** a card without a certificate, or from a maker that Miftah21 does not know, gets only a quiet note. Before a seed goes in,
  Miftah21 asks once: "Do you know who made this card?" It also asks when it could not check the maker
- **One clear red message** when the certificate does not match the card. After that, the card can only be unlocked, emptied and reset
- Before the PIN, the page "Your card" shows less about the card
- **"Amounts not proven":** a calmer text, and a page that explains what it means
- **"Unusual address":** a clearer text when money comes back to you on an address with a very high number, with the number and the path
- When the QR code of a signed payment is gone, because the app was in the background, the start page says what to do
- A finished certificate check is not repeated for the same card while the app is open
- User guide: what anybody can read from your card, and what to do with a red card
- [Anyone can check the app file](docs/REPRODUCIBLE-BUILD.md)
- Bouncy Castle 1.87

Thanks to [@bastien-satochip](https://github.com/bastien-satochip) for his review of beta.1 and the ideas behind these improvements.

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
