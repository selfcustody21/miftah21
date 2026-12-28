<p align="center"><img src="docs/images/miftah21-logo.png" alt="Miftah21 logo" width="140"></p>

<h1 align="center">Miftah21</h1>

<p align="center">Bitcoin Card Signer, by SelfCustody21</p>

> **This is a beta version. Use small amounts only, and keep your seed backup.**

Miftah21 is an Android app for Satochip cards. You hold the card against your phone, and Miftah21 talks to it over NFC. It works
offline: the app has no internet access at all.

Independent app, not made by Satochip.

## What it does

- Sets up a card, imports a seed, changes or unlocks the PIN, names or resets the card
- Shows if a card is verified by its maker
- Exports the public key for your wallet app
- Checks that an address belongs to your card or vault
- Signs payments by QR code, for a single wallet or a multisig vault

It does not create a seed. It does not show a balance, and it cannot send: your wallet app does that.

## Documents

| | |
|---|---|
| [User guide](docs/USER-GUIDE.md) | Every menu item, and the steps with BlueWallet and Nunchuk |
| [For testers](docs/TESTING.md) | How to install, check the download, test and report |
| [How it works](docs/TECHNICAL.md) | All rules, limits and checks |
| [Security](SECURITY.md) | What Miftah21 protects against, what it does not, and how to report a security problem |
| [Privacy](PRIVACY.md) | What is stored |
| [Changes](CHANGELOG.md) | What is new in each version |
| [Contributing](CONTRIBUTING.md) | How to build it and help |

## What was tested

**There was no outside security audit.** Miftah21 was tested with automatic tests, in an emulator with a made-up card, and by one
person with real cards.

| On real cards | Applet 0.12 | Applet 0.16 |
|---|---|---|
| Read the card, enter the PIN | worked | worked |
| Set up card | worked | worked, with a card name |
| Import seed | worked, from a QR code | worked |
| Export wallet | worked, BlueWallet | worked, BlueWallet and Nunchuk |
| Sign payment | worked once, BlueWallet | worked, BlueWallet (single wallet) and Nunchuk (vault) |
| Factory reset | worked, five taps | worked, one tap |
| Change PIN, unlock PIN, card name | not tested | worked |
| Verify an address in a vault | worked on a real card; the applet version was not written down | |

**Not tested on a real card:** applet 0.13, 0.14 and 0.15, Remove seed, saved vaults, verifying an address of a single wallet, and
signing with the real Sparrow and Bitcoin Keeper apps. Few phone models were tried.

## Requirements

- Android 8 or newer, with NFC
- A Satochip card with applet 0.12 or newer. Other cards are refused.
- To sign by QR code: a wallet app on **another** phone or computer

## Is it really offline?

You can check it yourself. Android gives an app no internet without the INTERNET permission, and Miftah21 does not have it. On a
computer with the Android SDK:

```
aapt2 dump permissions Miftah21-<version>.apk
```

It must show only NFC, CAMERA, HIDE_OVERLAY_WINDOWS, and one that starts with the app's own name (it lets nobody in). The build
stops if any other permission is added. How to build it yourself is in [CONTRIBUTING.md](CONTRIBUTING.md#build).

## Addresses

Website: selfcustody21.com
Source code: github.com/selfcustody21/miftah21

Get the app only from the releases of this repository, and [check the download](docs/TESTING.md#2-check-the-download).

Developed by SelfCustody21 with AI assistance.

## License

Copyright (C) 2026 SelfCustody21. License: [GNU General Public License, version 3](LICENSE) (`GPL-3.0-only`).

You may use, study, change and share this app. If you share a changed version, you must share its source code under the same
license. There is no warranty.

The names and logos of Miftah21 and SelfCustody21, and the Miftah21 app icon, are **not** covered by this license. This does not
limit what you may do with the code. You may share them unchanged with unchanged copies of the app. If you share a changed version,
use your own name, logo and icon. The exact words are in [NOTICE](NOTICE).

Libraries and fonts of other people keep their own licenses, see [third-party software](third_party/README.md).

A changed version also needs its own app ID. Otherwise Android cannot install it next to Miftah21.
