<p align="center"><img src="docs/images/miftah21-logo.png" alt="Miftah21 logo" width="140"></p>

<h1 align="center">Miftah21</h1>

<p align="center">Bitcoin Card Signer, by SelfCustody21</p>

> **This is a beta version. Use small amounts only, and keep your seed backup.**

Miftah21 is an app for Satochip cards. You hold the card against your phone, and Miftah21 talks to it over NFC.

<p align="center">
<a href="https://youtu.be/ABN5M05raNM"><img src="docs/images/readme-video.png" width="700" alt="Picture of the overview video with a play button. Left, the words: Sign Bitcoin with a card. Right, a phone with the page Check the payment, and a white card with a lock next to it."></a>
</p>

<p align="center"><a href="https://youtu.be/ABN5M05raNM">See Miftah21 in 84 seconds (opens YouTube)</a></p>

- **Works offline:** the app has no internet access at all.
- **Not tied to one wallet app:** it uses open standards and works with wallet apps that can show and scan payments (PSBT) as QR codes. BlueWallet and Nunchuk were tried with real cards.
- **Only by QR code:** payments go between Miftah21 and your wallet app by camera, with no cable, no Bluetooth and no internet.
- **Its own keyboard:** you type your PIN, PUK, passphrase and seed words inside Miftah21, not with the keyboard app of your phone.
- **Screenshots are blocked.** [What Miftah21 protects against, and what not](SECURITY.md)

**Available now for Android.** An iPhone version is planned for the future.

**Independent project.** Miftah21 is made by SelfCustody21. It is not affiliated with Satochip, and not made or approved by them. The same is true
for the wallet apps named here. All names belong to their owners. Miftah21 uses open-source code from the Satochip project, and we are thankful for it.

## How to use it

<p align="center">
<img src="docs/images/readme-steps.png" width="700" alt="Three pages of Miftah21 next to each other. 1: the start page with the words Tap your card. 2: the page Check the payment, with the amount, the address of the receiver, the fee and the button Sign with card. 3: the page Signed, with the green line Signed. Nothing changed. and a QR code, which is blurred in this picture.">
</p>

1. Tap your card
2. Check the payment
3. Sign, and scan the QR code with your wallet app

The pictures show a demo wallet. This is a beta version, **not independently audited**.

**[Open the guide with pictures](docs/USER-GUIDE.md)**

1. [Set up a new card (PIN and PUK)](docs/USER-GUIDE.md#1-set-up-a-new-card-pin-and-puk)
2. [Import your seed](docs/USER-GUIDE.md#2-import-your-seed)
3. [Connect your wallet app](docs/USER-GUIDE.md#3-connect-your-wallet-app)
4. [Sign a payment](docs/USER-GUIDE.md#4-sign-a-payment)
5. [Check an address](docs/USER-GUIDE.md#5-check-an-address)
6. [Save a vault](docs/USER-GUIDE.md#6-save-a-vault)
7. [Forgot your PIN?](docs/USER-GUIDE.md#7-forgot-your-pin)

## Download

Get Miftah21 only from https://github.com/selfcustody21/miftah21/releases

Each version has three files:

- the app: `Miftah21-v0.1.0-beta.2.apk`
- `SHA256SUMS.txt`, with the SHA-256 of the app
- `SHA256SUMS.txt.asc`, the PGP signature of that file

**[Check the download](docs/TESTING.md#2-check-the-download) before you install it.** You need these two numbers:

- **Certificate SHA-256 of the app:**
  `80ab43d5bf1281bd93d1632784800ece879b11f0d00ca5eb9310b2ed1eb40592`
- **PGP key fingerprint:**
  `3971 B8B0 D730 22C6 7B7F C12F 7F8A 269C EEE7 512C`

Get the PGP key: [openpgp.org](https://keys.openpgp.org/search?q=contact%40selfcustody21.com) or
[our website](https://selfcustody21.com/assets/guides/selfcustody21-pgp-pubkey.asc)

## Which card do I need?

- **Ready-made:** a Satochip card.
- **DIY:** make your own card from an empty Java Card and the open-source Satochip applet: https://github.com/Toporin/SatochipApplet

For a DIY card, we recommend the NXP JCOP4 J3R180. The NXP JCOP3 J3H145 also works.

The applet and its instructions are in the Satochip project. Miftah21 does not install it. **Installing the applet again erases the
seed, keys and PIN on the card. Keep your seed backup.**

Miftah21 treats a DIY card as a normal card. It only cannot show who made it. You see one of these two results:

- **No certificate:** Normal for a DIY card. Bought as an original Satochip? Contact Satochip.
- **Maker not known to Miftah21:** Normal for a DIY card or a card from another maker. Bought as an original Satochip? Contact Satochip.

Before you import a seed into such a card, Miftah21 asks once if you know who made it.

## What it does

- Sets up a card, imports a seed, changes or unlocks the PIN, names or resets the card
- Shows if a card is verified by its maker
- Exports the public key for your wallet app
- Checks that an address belongs to your card or vault
- Signs payments by QR code, for a single wallet or a multisig vault

It does not create a seed. It does not show a balance, and it cannot send: your wallet app does that.

## Planned

- Taproot, for cards with applet 0.16-0.1 or newer
- An iPhone version
- Anti-klepto (anti-exfil), if the Satochip applet supports it

## Documents

| Document | What is in it |
|---|---|
| [User guide](docs/USER-GUIDE.md) | Every menu item, and the steps with BlueWallet, Nunchuk and Sparrow |
| [For testers](docs/TESTING.md) | How to install, check the download, test and report |
| [How it works](docs/TECHNICAL.md) | All rules, limits and checks |
| [Security](SECURITY.md) | What Miftah21 protects against, what it does not, and how to report a security problem |
| [Privacy](PRIVACY.md) | What is stored |
| [Changes](CHANGELOG.md) | What is new in each version |
| [Check the app file](docs/REPRODUCIBLE-BUILD.md) | How to build the app yourself and compare it with the download |
| [Contributing](CONTRIBUTING.md) | How to build it and help |

## Tested cards

**There was no outside security audit.** Miftah21 was tested with automatic tests, in an emulator with a made-up card, and by one
person with these real cards:

- **Chip: J3R180. Applet: 0.12-0.5**
  - App version: early test versions
  - What worked: set up, seed import, export, one single wallet payment, factory reset
- **Chip: J3R180 and J3H145. Applet: 0.16-0.2**
  - App version: 0.1.0-beta.1, version code 7
  - What worked: set up, seed import, saving vaults, checking addresses, one single wallet payment and one vault payment, both signed and sent
- **Chip: J3R180 and J3H145. Applet: 0.16-0.2**
  - App version: 0.1.0-beta.1, version code 8
  - What worked: update with the saved vaults kept, set up, seed import, unlock PIN with the PUK
- **Chip: J3H145. Applet: 0.16-0.2**
  - App version: 0.1.0-beta.1, version code 10
  - What worked: installed from scratch, set up with PUK, seed import with passphrase, export, checking addresses, saving and renaming a vault, unlock PIN, change PIN, a card moved away too early, one single wallet payment and one vault payment, both signed and sent
- **Chip: NXP JCOP3 J3H145. Applet: 0.16-0.2**
  - App version: 0.1.0-beta.2, version code 14
  - What worked on one phone: update from beta.1 with saved vaults, one single wallet payment and one vault payment, also with leaving the app while the QR code is shown
  - What worked on a Samsung Galaxy S10e with Android 9: the app runs, the card is read, and the PIN works
  - Not tried with a real card: a red card, a card from another maker, a card that never finishes the check, and "Unusual address"

Version 0.1.0-beta.1 was published with version code 13. Compared with version code 10, only two short texts about the card's maker were
added. Parts of the app were changed after version codes 7 and 8.

Remove seed, and signing a vault payment without the vault, also worked with a real card in a test version. The wallet apps in the
tests with real cards were BlueWallet and Nunchuk.

**Not tested with a real card:** applet 0.13, 0.14 and 0.15, unlock PIN with applet 0.15 or older, and signing with the real Sparrow and
Bitcoin Keeper apps. Few phone models were tried.

More tests may follow. [Tell us](docs/TESTING.md#5-report) if you tested another card. Details for each function are in
[How it works](docs/TECHNICAL.md).

## Requirements

- Android 8 or newer, with NFC
- A Satochip card with applet 0.12 or newer, see [Which card do I need?](#which-card-do-i-need) Other cards are refused.
- To sign by QR code: a wallet app on **another** phone or computer

## Is it really offline?

You can check it yourself. Android gives an app no internet without the INTERNET permission, and Miftah21 does not have it. On a
computer with the Android SDK:

```
aapt2 dump permissions Miftah21-v0.1.0-beta.2.apk
```

It must show only NFC, CAMERA, HIDE_OVERLAY_WINDOWS, and one that starts with the app's own name (it lets nobody in). The build
stops if any other permission is added. How to build it yourself is in [CONTRIBUTING.md](CONTRIBUTING.md#build).

## Addresses

- Website: [selfcustody21.com](https://selfcustody21.com)
- Source code: [github.com/selfcustody21/miftah21](https://github.com/selfcustody21/miftah21)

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
