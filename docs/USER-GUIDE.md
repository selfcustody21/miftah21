# User guide

> **This is a beta version. Use small amounts only, and keep your seed backup.**

There was no outside security audit. What was tried on real cards is in the [README](../README.md#tested-cards).

**Three things to know first**

- **Your seed words are your bitcoin.** Keep them on paper or metal. If the card breaks, only they can bring your bitcoin back.
- **PIN:** opens the card. **PUK:** unlocks the card after too many wrong PINs. Keep the PUK away from the card.
- **Master fingerprint:** 8 characters that show which seed is on the card. Write it next to your backup.

## Start

1. Turn NFC on, open Miftah21, and hold the card against the back of your phone.
2. Miftah21 shows the card: applet version, PIN tries left, seed, and who made it.
3. Tap **Enter PIN**, type the PIN, and hold the card again. Now you see the name, the fingerprint and the whole menu.

The menu shows only what works for your card now. If you leave Miftah21, it forgets everything and you start again with a tap.

**Colors:** green means that it was proven: by the card, or by Miftah21 from the keys of your card or vault. For a vault, green also needs that it is saved, or that you compared its public keys. Orange is something unusual. Red is danger: stop and read. Gray is normal.

**Who made the card?**

- **Verified by Satochip:** Satochip signed it.
- **No certificate:** Normal for a DIY card. If you bought it as an original Satochip, ask the seller.
- **Maker not known to Miftah21:** The card has a certificate, but Miftah21 cannot tell who made the card. This can be a DIY or
  small-business card.
- **Certificate does not match this card:** It may be a fake card. **Do not use it.**

## Menu

### Set up card

For a new card.

1. Choose a PIN of 4 to 16 characters and type it twice.
2. Write the PUK on paper, then type it back.
3. Give the card a name, or skip it.
4. Hold the card until Miftah21 says that it is set up.

### Import seed

For a card without a seed. Miftah21 does not make seeds: you need 12 or 24 English words (BIP39).

1. Be alone, without cameras.
2. Type the words, or scan a seed QR code.
3. Compare every word with your backup.
4. If you use a passphrase, enter it twice. Most people have none: then tap "I don't have a passphrase". A wrong passphrase opens a different wallet.
5. **Compare the master fingerprint with your backup.** If you never wrote it down, do it now.
6. Enter the PIN and hold the card.

If Miftah21 says "Do not use this card", remove that seed again.

Miftah21 does not import a seed into a card with the red message "Certificate does not match this card". A card without a certificate, or
from a maker that Miftah21 does not know, works as before.

### Export wallet

Connects your wallet app with your card. Miftah21 gives the app the **public key (xpub)**, so it can show your balance and make
addresses. **This is not your private key. It cannot spend your bitcoin.** The private key never leaves the card.

Anyone who has the public key can see your balance and history. Share it only with an app you trust.

1. Choose **Single wallet**, or **Vault** if several cards or people sign together.
2. Leave the address type as it is, if you are not sure: Native SegWit.
3. Enter the PIN and hold the card.
4. Tap **Show public key (xpub)**.
5. Scan the QR code with your wallet app, and compare the master fingerprint there.

In your wallet app, choose the same address type as in Miftah21. Do not choose Taproot. Miftah21 cannot sign for it yet. Taproot is
planned for a later version, for cards with applet 0.16-0.1 or newer.

**Custom path** is for experts, with at most 8 steps. Miftah21 cannot verify addresses or sign payments of a **single wallet** with a path of
its own. Use it only for a vault, or with another signing app.

### Verify address

Do this before you give an address to somebody. A hacked wallet app could show a false one.

1. Scan, type or paste the address. Miftah21 finds the wallet or the saved vault by itself.
2. If you have saved vaults, unlock them with your fingerprint or screen lock.
3. Enter the PIN and hold the card.
4. A vault that is not saved: Miftah21 asks you to scan it. **Compare every public key with your own backup.** You do not need to enter
   the address again.

**What green means**

- **Single wallet:** the address belongs to the seed on your card.
- **Vault:** the address belongs to this vault, your card is one of its keys, and the vault is saved, or you ticked "I compared all
  public keys with my backup". Miftah21 cannot know if the vault itself is the right one. Only your backup can tell. So tick it only
  after you really compared every key.

Without the tick you can go on, but the result is orange: the address matches the vault that you scanned, but nobody confirmed its
keys. The tick counts only for this one scan. You do not have to save the vault.

If Miftah21 says that a saved vault has the same master fingerprint with another path, stop and think. It can be a second vault of
yours. If you have only one vault, do not use this one.

"Found in" without green is not finished: your card must still prove it. "Miftah21 did not find
this address" means: do not use it until you are sure. Scan your vault, search further, or use another account number.

After the card proved that it is part of the vault, you can **save the vault** on this phone. Saving needs the tick too. A saved vault does not ask again. See [Saved vaults](#saved-vaults).

### Sign payment

You need the wallet app on **another** phone or computer.

1. In the wallet app make the payment, and show it as a QR code.
2. In Miftah21 open **Sign payment** and scan it.
3. Single wallet: enter the PIN and hold the card once, so that Miftah21 can read your public key. This tap signs nothing.
   Vault: if you have saved vaults, unlock them. Miftah21 finds the right one, and shows its name on the next page.
   If you cancel the screen lock, choose **Open saved vaults** to try again. You cannot sign while they are locked.
   If the page says **Compare with saved vaults**, choose it. Miftah21 must do this before you can continue without the vault.
   If the phone cannot open them any more, delete them there and scan your vaults again.
   Vault that is not saved: scan it. You can continue without it, but then your change also looks like money that leaves you, and
   Miftah21 cannot prove that all inputs are from the same vault.
4. **Check every address and amount.** Compare the address with the person you pay. Look at the fee and at every warning.
   "Change checked" in green, with a check mark, means: Miftah21 itself proved that the rest of your money comes back to you. It says
   nothing about the receiver or the fee.
   **More details** shows the rest: the change address, the fee rate, and who signed.
5. Choose **Sign with card**, enter the PIN, and hold the card still.
6. "Signed. Nothing changed." and the QR code come on one page. Scan it with your wallet app. Check it there once more, then send, or
   sign with the next card. If your wallet app cannot read the code, try **Easier to scan**, then **Other QR type**.

If Miftah21 cannot check the amounts, it shows an orange box: the real fee could be **much higher**. This is common with some wallet
apps. You must tick that you understand it before you can sign. **If your wallet app asks you to sign this payment again, stop.**

Miftah21 refuses a payment if something in it is false or cannot be proven, and says why.

**Two vaults with the same signers:** if only one is saved, a payment from the other one is refused in red. If it really is your second
vault, open **Verify address**, scan an address and the vault, compare it with your backup, tap a card, and save it. Then both work.

### Change PIN

Type the old PIN, then the new one twice. The PUK stays the same. A wrong old PIN uses one try.

If Miftah21 says that it is not sure, the card was moved too early. Check the PIN with a new tap before you rely on it.

### Unlock PIN

Appears when too many wrong PINs locked the card. You need the PUK. What happens then depends on the
[card version](#card-versions). No PUK? Then you need a factory reset and your seed words.

You can see the PUK while you type. The hyphens appear by themselves. If another app made your PUK, choose "My PUK is from another app"
and type it exactly as you wrote it down.

### Card name

A name that is stored on the card, in any language. Anyone with the PIN can read it, so write no secrets in it. An empty name
removes it.

### Remove seed

Deletes the seed from the card. The PIN, PUK and name stay. **Without your seed words the bitcoin is lost forever.**

### Factory reset

Erases everything on the card: seed, PIN, PUK and name. It needs no PIN. **Without your seed words the bitcoin is lost forever.**
A card with 0.16 needs one tap. A card with 0.12-0.4 to 0.15 needs five taps: Miftah21 counts them for you. Keep all other cards away then.

## Settings

- **Appearance:** Light, Dark, or like your phone.
- **Saved vaults:** see below.
- **About:** version, licenses, addresses, and **Copy report info** for a problem report.

### Saved vaults

Only if you want it. Miftah21 keeps the vault configuration, encrypted, on this phone. You need a screen lock. A saved vault shows the
full balance and history, but it cannot spend. **It is not a backup:** keep your own backup of the vault. You can rename and delete
it here. If you remove the screen lock of the phone, scan the vault again.

## "Another app can read your screen"

Some apps have accessibility access. They can read what Miftah21 shows, press buttons and cover the screen. Password managers and screen
readers may need this. A harmful app can use it too.

Miftah21 shows you the names of these apps on an orange page. Apps that came with your phone are not in the list.

- **You do not know an app in the list:** choose **Open settings** and turn off its access. Then come back.
- **You know all of them:** choose **I know these apps, continue**. The page comes again only when a new app gets the access.

An app can give itself any name. Look at the small text below it too: that is its package name. This page is a warning and not full
protection. It cannot stop such an app.

## Screen readers

**Android 14 and newer:** nothing to do if you use only the screen reader that came with your phone. If another app has accessibility
access too, it is as on Android 8 to 13.

**Android 8 to 13:** every app with accessibility access could read your secrets there. So Miftah21 hides the PIN, PUK, passphrase, seed words,
their keyboards and the public key that you export from all of them. If you need a screen reader, choose **Use a screen reader** at the top of the page. It
counts until you leave Miftah21. Other apps with accessibility access can then read your secrets too.

## Before you give a card away

Remove the seed or do a factory reset. Then read the card again **with another phone or another reader**, and see that it has no seed.
Special hardware between the phone and the card could fake one answer, for example "Seed removed" or "Card reset".

## With BlueWallet

The names of the buttons can change with a new version of BlueWallet.

**Single wallet**

1. Miftah21: **Export wallet**, **Single wallet**.
2. BlueWallet: import a wallet and scan the QR code. It becomes a watch-only wallet.
3. Compare the fingerprint. In the wallet's settings turn on **Use with Hardware Wallet**.
4. To pay: make the transaction in BlueWallet, scan it in Miftah21, sign, then in BlueWallet choose **Scan Signed Transaction**.

**Vault**

1. Miftah21: **Export wallet**, **Vault**. Do it for each card.
2. BlueWallet: create a **Multisig Vault** and import the public key of each card with its QR code. Use the same address type as in Miftah21.
3. For Miftah21: **Export Coordination Setup** in BlueWallet, then **Scan vault** in Miftah21.

If Miftah21 says that the fingerprint is unknown, export the wallet from Miftah21 again and add it to BlueWallet again. Leave BlueWallet's
settings for the old UR version 1 and for BBQr off: with them on it was not tried.

*Single wallet: worked with real cards. Vault: only checked in the code of BlueWallet.*

## With Nunchuk

1. Miftah21: **Export wallet**, **Vault**. Do it for each card.
2. Nunchuk: add each public key as an **air-gapped** key, then create the wallet.
3. For Miftah21: export the wallet configuration in Nunchuk as **BC-UR2** or **BC-UR2 (legacy)**, then **Scan vault** in Miftah21.
4. To pay: make the transaction in Nunchuk, **Export via QR**, scan it in Miftah21, sign, then **Import via QR** in Nunchuk.

*Signing with a vault worked with a real card with applet 0.16.*

Sparrow and Bitcoin Keeper: see [How Miftah21 works](TECHNICAL.md#use-it-in-sparrow). They were not tried with a real card.

## Card versions

Miftah21 shows the applet version after the first tap. The software on a card cannot be updated by Miftah21.

| | 0.12 | 0.16 |
|---|---|---|
| Who made the card | shown after the PIN | shown at once |
| Factory reset | five taps (from 0.12-0.4) | one tap |
| Unlock PIN | the PUK unlocks your **old** PIN. If you forgot it, you need a factory reset | the PUK unlocks the card and you choose a **new** PIN |
| Reset while the PIN is locked | the card may refuse to be set up again. Use the PUK first | no known problem |
| New identity after a seed change | possible up to 0.12-0.5. Miftah21 then compares the fingerprint | no |
| Taproot | the card cannot | not in Miftah21 yet |

0.13 to 0.15 are like 0.12 in most things, and were not tried on a real card. Older than 0.12 is not supported.

## If something goes wrong

- **The card is not found.** Move it slowly over the back of the phone. Take it out of a wallet with other cards. Check that NFC is on.
- **The card moved too early.** Lift it, then hold it again. Nothing is sent twice by itself. Miftah21 tells you what it knows. Follow the text on the screen.
- **PIN tries are almost gone.** Stop guessing. Find your PUK first.
- **The card is lost or broken.** Import your seed words into a new card. If somebody could have both the card and the PIN, move your
  bitcoin to a new seed.
- **"Something covers part of this screen"** (Android 8 to 11). Wait until the volume bar closes, or close chat bubbles, side panels, screen
  filters and other floating apps. Then touch the page again. The Back button of the phone always works.
- **A problem in the app?** See [For testers](TESTING.md#5-report). Never tell anybody your PIN, PUK or seed words.
