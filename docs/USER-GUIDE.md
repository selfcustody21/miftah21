# User guide

> **This is a beta version. Use small amounts only, and keep your seed backup.**

There was no outside security audit: Miftah21 is **not independently audited**. What was tried on real cards is in the
[README](../README.md#tested-cards).

The pictures show a demo wallet and a made-up card, and fit version 0.1.0-beta.2. QR codes and one address are blurred on purpose.

**Chapters**

- [Before you start](#before-you-start)
- [1. Set up a new card (PIN and PUK)](#1-set-up-a-new-card-pin-and-puk)
- [2. Import your seed](#2-import-your-seed)
- [3. Connect your wallet app](#3-connect-your-wallet-app)
- [4. Sign a payment](#4-sign-a-payment)
- [5. Check an address](#5-check-an-address)
- [6. Save a vault](#6-save-a-vault)
- [7. Forgot your PIN?](#7-forgot-your-pin)
- [Good to know](#good-to-know)

**Three things to know first**

- **Your seed words are your bitcoin.** Keep them on paper or metal. If the card breaks, only they can bring your bitcoin back.
- **PIN:** opens the card. **PUK:** unlocks the card after too many wrong PINs. Keep the PIN and the PUK away from the card.
- **Master fingerprint:** 8 characters that show which seed is on the card. Write it next to your backup.

## Before you start

1. Turn NFC on and open Miftah21.
2. Hold the card against the back of your phone. You see the page **Your card**. A card with applet 0.16 also shows at
   once who made it.
3. Is the card new? Then go to chapter 1.
4. Choose **Enter PIN**, type the PIN, and hold the same card again. Now you see the name, the seed, the applet
   version, the PIN tries left, the fingerprint and the whole menu.

<p align="center">
<img src="images/guide-start.png" width="460" alt="The start page of Miftah21, with the logo and the words Tap your card."><br>
Step 2: tap your card.
</p>

<p align="center">
<img src="images/guide-card.png" width="460" alt="The page Your card two times, next to each other. Left, before the PIN: PIN needed, Authenticity: No certificate with a quiet note that this is normal for a DIY card, and the button Enter PIN. Right, after the PIN: Ready, the card name, the master fingerprint, the PIN tries left, the seed, No certificate with the same quiet note, the applet version, and the menu."><br>
Step 2: before the PIN. Step 4: after the PIN. This is a DIY card without a certificate.
</p>

The menu shows only what works for your card now. If you leave Miftah21, it forgets everything and you start again with a tap.

More: [Colors](#colors), [Who made the card?](#who-made-the-card), [What anybody can read from your card](#what-anybody-can-read-from-your-card), [If something goes wrong](#if-something-goes-wrong)

## 1. Set up a new card (PIN and PUK)

> **Write the PIN and the PUK on paper. Never take a photo of them.** Miftah21 does not save the PUK and cannot show it later.

1. Choose **Set up card**.
2. **Choose a PIN** of 4 to 16 characters, and type it twice.
3. You see the page **Your PUK**. Write the PUK on paper, then choose **I wrote it down**.
4. **Type the PUK** from your paper.
5. Give the card a name, or choose **Skip**. Write no secrets in the name.
6. Hold the card until you see **Card set up**.

<p align="center">
<img src="images/guide-set-up.png" width="460" alt="Two pages next to each other. Left: Choose a PIN, with the PIN shown only as dots. Right: Type the PUK, with an empty field for 12 characters. Both have the keyboard of Miftah21."><br>
Step 2: choose a PIN. Step 4: type the PUK.
</p>

Keep the PIN and the PUK away from the card.

## 2. Import your seed

For a card without a seed. **Miftah21 cannot create a seed.** You need 12 or 24 English words (BIP39) that you already have.

> **Type the words only when nobody and no camera can see the screen. Never take a photo of the words.**

1. Choose **Import seed**, then **12 words** or **24 words**. If you have a seed QR code, choose **Scan seed QR**.
   Is the maker of the card not known, or could Miftah21 not check it? Then it first asks: "Do you know who made this card?" See [Who made the card?](#who-made-the-card)
2. Type the first letters of each word, then choose the word.
3. Compare every word with your backup.
4. Most people have no passphrase: then choose **I don't have a passphrase**. If you use one, enter it twice.
   A wrong passphrase opens a different wallet, and Miftah21 cannot see the mistake.
5. **Compare the master fingerprint with your backup.** If you never wrote it down, do it now. Then choose **It is right**.
6. Enter the PIN, and hold the card until you see **Seed imported**.

<p align="center">
<img src="images/guide-maker.png" width="460" alt="The page Do you know who made this card? A quiet note says: It has no certificate. That is normal for a DIY card. Bought as an original Satochip? Contact Satochip first. Below it are two buttons that look the same: Yes, continue, and No, go back."><br>
Step 1: this question does not come for a card that is verified.
</p>

<p align="center">
<img src="images/guide-import.png" width="460" alt="The page Word 3 of 12, with one typed word, the button to choose it, and the keyboard of Miftah21."><br>
Step 2: type each word.
</p>

> **Does Miftah21 say "Do not use this card"?** Then the wrong seed is on the card. Remove that seed again.

More: [Who made the card?](#who-made-the-card)

## 3. Connect your wallet app

Your wallet app gets the **public key (xpub)** of your card. With it, the app can show your balance and make addresses. **This is not your
private key. It cannot spend your bitcoin.** The private key never leaves the card.

> **Anyone who has the public key can see your balance and history.** Share it only with an app you trust.

1. Choose **Export wallet**, then **Single wallet**. If several cards or people sign together, choose **Vault**.
2. Leave the address type as it is, if you are not sure: **Native SegWit**. Then choose **Continue**.
3. Enter the PIN and hold the card.
4. Choose **Show public key (xpub)**.
5. Scan the QR code with your wallet app. Choose the same address type there as in Miftah21.
6. Compare the master fingerprint in your wallet app with the one in Miftah21.

<p align="center">
<img src="images/guide-export.png" width="460" alt="The page Public key (xpub), with the wallet, the type, the master fingerprint, the path and a large QR code. The QR code is blurred in this picture."><br>
Step 5: scan this QR code.
</p>

Do not choose Taproot in your wallet app. Miftah21 cannot sign for it yet.

More: [With BlueWallet](#with-bluewallet), [With Nunchuk](#with-nunchuk), [With Sparrow](#with-sparrow), [Address types and custom path](#address-types-and-custom-path)

## 4. Sign a payment

You need your wallet app on **another** phone or computer.

1. **In the wallet app:** make the payment, and show it as a QR code.
2. **In Miftah21:** choose **Sign payment** and scan the QR code.
3. You see the page **Read public key**. Choose **Continue**, enter the PIN and hold the card once. This tap signs nothing.
   For a vault, this step is different: see [Sign with a vault](#sign-with-a-vault).
4. **Check every address and amount.** Compare the whole address with the one you got from the person you pay. Look at the fee and at
   every warning.
5. Choose **Sign with card**, enter the PIN, and hold the card still.
6. You see "Signed. Nothing changed." Scan the new QR code with your wallet app. Check the payment there once more, then send, or
   sign with the next card.

<p align="center">
<img src="images/guide-payment.png" width="460" alt="Two pages next to each other. Left: Check the payment, with the amount, the address of the receiver, the fee, a green line that the change was checked, and the button Sign with card. Right: the page after signing, with a large QR code for the wallet app, which is blurred in this picture."><br>
Step 4: check the payment. Step 6: scan this QR code.
</p>

> **Orange box "Amounts not proven"?** Your wallet app did not send the proof for the amounts. This is common. Tick "I sign this payment
> only once", and **sign this payment only once**. If your wallet app asks for a new signature, stop.

> **Orange box "Unusual address"?** Money comes back to you on an address with a very high number. If you did not choose this, do not sign.

Miftah21 refuses a payment if something in it is false or cannot be proven, and says why.

More: [Amounts not proven](#amounts-not-proven), [Unusual address](#unusual-address), [About the payment page](#about-the-payment-page),
[Sign with a vault](#sign-with-a-vault)

## 5. Check an address

Do this before you give an address to somebody. A hacked wallet app could show a false one.

1. Choose **Verify address**.
2. Choose **Scan address**, **Type address** or **Paste address**. Miftah21 finds the wallet or the saved vault by itself.
3. If you have saved vaults, unlock them with your fingerprint or screen lock.
4. Enter the PIN and hold the card.
5. Is the result green? Then the address belongs to the seed on your card, or to your saved vault.

<p align="center">
<img src="images/guide-verify.png" width="460" alt="The page Verify address. A green line says: This address belongs to your card. The middle of the address is blurred in this picture."><br>
Step 5: the result is green.
</p>

> **"Miftah21 did not find this address"** means: do not use it until you are sure. Scan your vault, search further, or use another
> account number.

"Found in" without green is not finished: your card must still prove it. Choose **Check with card**.

More: [What green means for an address](#what-green-means-for-an-address). For a vault that is not saved, go to chapter 6.

## 6. Save a vault

**You can save a vault only after you checked one of its addresses with your card.** So this chapter starts like chapter 5.

Save a vault only if you want it. A saved vault does not ask again for its public keys. You need a screen lock on your phone.

1. Choose **Verify address**, and scan an address of the vault.
2. Choose **Scan vault**. Show the vault configuration in your wallet app as a QR code, and scan it. You do not need to enter the address
   again.
3. **Compare every public key with your own backup.** Then tick "I compared all public keys with my backup".
4. Choose **Check this address**, then **Check with card**. Enter the PIN and hold the card.
5. Is the result green? Choose **Save this vault**, then **Save on this phone**.
6. Give the vault a name, choose **Save**, and unlock with your fingerprint or screen lock.

<p align="center">
<img src="images/guide-vault.png" width="460" alt="Two pages next to each other. Left: Vault name, with the name Savings vault and the button Save. Right: Saved vaults, with one vault that needs 2 of 3 signatures."><br>
Step 6: give it a name. Later: Settings, Saved vaults.
</p>

> **A saved vault is not a backup.** Keep your own backup of the vault. A saved vault shows the full balance and history, but it cannot
> spend.

> **Tick only after you really compared every key.** Miftah21 cannot know if the vault itself is the right one. Only your backup can tell.

More: [What green means for an address](#what-green-means-for-an-address), [Saved vaults](#saved-vaults)

## 7. Forgot your PIN?

**Read this first:**

- **Unlock PIN** appears in the menu only after too many wrong PINs locked the card.
- You need the PUK. No PUK? Then you need a factory reset and your seed words.
- **Only a card with applet 0.16 lets you choose a new PIN.** With applet 0.12 to 0.15, the PUK unlocks only your **old** PIN. If you
  forgot it, you need a factory reset and your seed words. To see the applet version without the PIN, hold the card against your phone once.
  Then open **Settings**, **About**, tap **Copy report info**, and paste it into a note.

With applet 0.16:

1. Hold the card against your phone. The page **Your card** says **PIN locked**.
2. Choose **Unlock PIN**, then **Continue**.
3. Type the PUK from your paper. Check every character: a wrong PUK uses one try.
4. Choose a new PIN, and type it twice. Write it on paper.
5. Hold the card until you see **Card unlocked**.

<p align="center">
<img src="images/guide-unlock.png" width="460" alt="The page Your PUK, with the number of PUK tries left, an empty field for 12 characters and the keyboard of Miftah21."><br>
Step 3: type the PUK.
</p>

You can see the PUK while you type. The hyphens appear by themselves. If another app made your PUK, choose **My PUK is from another app**
and type it exactly as you wrote it down.

> **PIN tries are almost gone? Stop guessing.** Find your PUK first.

> **All PUK tries used up?** With applet 0.16, only a factory reset is left, and you need your seed words. With applet 0.12 to 0.15, the
> card may never work again, also after a factory reset. This was not tried with a real card.

More: [Card versions](#card-versions), [Factory reset](#factory-reset)

## Good to know

### Colors

- **Green:** it was proven, by the card, or by Miftah21 from the keys of your card or vault. For a vault, green also needs that it is
  saved, or that you compared its public keys.
- **Orange:** something unusual.
- **Red:** danger. Stop and read.
- **Gray:** normal.

### Who made the card?

- **Verified by Satochip:** Satochip signed it.
- **No certificate:** Normal for a DIY card. Bought as an original Satochip? Contact Satochip.
- **Maker not known to Miftah21:** Normal for a DIY card or a card from another maker. Bought as an original Satochip? Contact Satochip. It
  can also be a newer card than your version of Miftah21 knows. So look for a new version of Miftah21.
- **Red: "This card cannot be used with Miftah21."** See below.

A card with applet 0.12 to 0.15 can show its maker only after the PIN.

**"Do you know who made this card?"** Miftah21 asks this once before you import a seed into a card without a certificate, or from a maker that
it does not know. Did you make the card yourself, or do you know who made it? Then choose **Yes, continue**. With **No, go back** nothing is
changed.

It also asks when it could not check the maker. Then choose **No, go back**, and **Check again** on the page "Your card". It happens again?
Continue only if you know who made the card.

**The red message.** The certificate on this card does not match the card. It may be a fake card. Miftah21 imports no seed, exports no
public key, checks no address and signs nothing with it. You can still unlock it, remove the seed and reset it. A new card is checked right
after its setup, so this message can come at the end of the setup.

- **Did you buy it as an original Satochip?** Contact Satochip, not only the seller.
- **Did you make it yourself?** It may have a wrong certificate. Install the applet again. This erases the card, so you need your seed
  backup.
- **Is your seed already on it, and you did not make it yourself?** The seed may be stolen. Make a new seed on another device, and use your
  seed backup to move your bitcoin there. No backup? Do not erase the card. Use another wallet app that works with it.

A factory reset does not remove the certificate. The card stays red. Right after a reset, a new Miftah21 session may not see it, because a
card without a PIN does not answer this question. Miftah21 asks again at the end of the setup.

### What anybody can read from your card

A card answers some questions without the PIN. Any app that is a few centimeters away can read:

- that it is a Satochip card, and its applet version
- if it is set up, and if it has a seed
- how many PIN and PUK tries are left
- if 2FA is on
- who made it. Without the PIN only from applet 0.16 on
- a key of the card that is always the same, so the card can be recognized again. Only some old cards (applet up to 0.12-0.5) can get a new
  one with a new seed

It **cannot** read the name, your public keys, your addresses, your balance or the master fingerprint.

Miftah21 hides some of this before the PIN. But the card itself tells it to every app.

- Somebody near your card can also type wrong PINs until it locks. So keep the PUK.
- Somebody who has the card can erase it without the PIN (from applet 0.12-0.4 on). So you must always have your seed backup.

A blocking sleeve stops readers nearby, as long as the card is in it.

### Amounts not proven

<p align="center">
<img src="images/guide-amounts.png" width="460" alt="Two pages next to each other. Left: Check the payment, with the orange box Amounts not proven, its link What does this mean?, the ticked line I sign this payment only once, and the button Sign with card. Right: the page behind the link, with the questions What happened? What is still sure? What could go wrong? and What should you do?"><br>
Chapter 4, step 4: the orange box with its tick. Next to it: the page behind "What does this mean?"
</p>

- **What happened?** Every coin comes from an earlier payment, and that payment proves how much the coin holds. Your wallet app left it out,
  often to keep the QR code small. So Miftah21 shows the amounts that your wallet app names, but cannot check them.
- **What is still sure?** The addresses, and how much goes to each one, are exactly as shown. Nobody can change them after you sign.
- **What could go wrong?** A hacked wallet app could name a wrong amount, and the rest would be lost as a fee. For that, the same payment must
  be signed twice. In a vault, these can be different signers.
- **What should you do?** Sign this payment only once. Your wallet app did not read the QR code? Show the same code again. Do not sign again.
  It asks for a new signature? Stop, and use another wallet app for this payment.
- **How can you avoid this message?** Pay with one coin only, if your wallet app lets you choose. Or use a wallet app that sends the proof.

### Unusual address

- **What happened?** Your wallet app chose an address very far down your list. It is really yours. Miftah21 calculated it itself.
- **What could go wrong?** Most wallet apps look only at the first addresses. If you install your wallet again, this money can seem to be gone.
- **What should you do?** If you did not choose this, do not sign. Did you sign already? Write down the number and the path. With them, the
  address can be found again. For a vault, you also need your backup of the vault.

You see this from address number 100,000 on. If you scanned the vault and did not confirm its keys, Miftah21 only says that the address is from
the vault you scanned.

### Address types and custom path

In your wallet app, choose the same address type as in Miftah21. Taproot is planned for a later version, for cards with applet 0.16-0.1
or newer.

**Custom path** is for experts, with at most 8 steps. Miftah21 cannot verify addresses or sign payments of a **single wallet** with a path of
its own. Use it only for a vault, or with another signing app.

### About the payment page

- **"Change checked"** in green, with a check mark, means: Miftah21 itself proved that the rest of your money comes back to you. It
  says nothing about the receiver or the fee.
- **More details** shows the rest: the change address, the fee rate, and who signed.
- **Your wallet app cannot read the signed QR code?** Try **Easier to scan**, then **Other QR type**.
- **The QR code is gone?** This happens when you leave Miftah21, also when the screen turns off. Did your wallet app not read it? Scan the
  same payment again and sign it again. As long as Android has not closed Miftah21, it refuses the payment if the amount of a coin has changed.

### Sign with a vault

After you scanned the payment, Miftah21 must know your vault.

- **You have saved vaults:** unlock them. Miftah21 finds the right one, and shows its name on the next page.
  - If you cancel the screen lock, choose **Open saved vaults** to try again. You cannot sign while they are locked.
  - If the page says **Compare with saved vaults**, choose it. Miftah21 must do this before you can continue without the vault.
  - If the phone cannot open them any more, delete them there and scan your vaults again.
- **Your vault is not saved:** choose **Scan vault (recommended)**. You can also choose **Continue without it**, but then your change also
  looks like money that leaves you, and Miftah21 cannot prove that all inputs are from the same vault.

Then go on with step 4 of [chapter 4](#4-sign-a-payment).

**Two vaults with the same signers:** if only one is saved, a payment from the other one is refused in red. If it really is your second
vault, open **Verify address**, scan an address and the vault, compare it with your backup, tap a card, and save it. Then both work.

### What green means for an address

- **Single wallet:** the address belongs to the seed on your card.
- **Vault:** the address belongs to this vault, your card is one of its keys, and the vault is saved, or you ticked "I compared all
  public keys with my backup".

Without the tick you can go on, but the result is orange: the address matches the vault that you scanned, but nobody confirmed its
keys. The tick counts only for this one scan. You do not have to save the vault. But saving needs the tick.

If Miftah21 says that a saved vault has the same master fingerprint with another path, stop and think. It can be a second vault of
yours. If you have only one vault, do not use this one.

### Change PIN

Type the old PIN, then the new one twice. The PUK stays the same. A wrong old PIN uses one try.

If Miftah21 says that it is not sure, the card was moved too early. Check the PIN with a new tap before you rely on it.

### Card name

A name that is stored on the card, in any language. Anyone with the PIN can read it, so write no secrets in it. An empty name
removes it.

### Remove seed

Deletes the seed from the card. The PIN, PUK and name stay. **Without your seed words the bitcoin is lost forever.**

### Factory reset

Erases everything on the card: seed, PIN, PUK and name. It needs no PIN. **Without your seed words the bitcoin is lost forever.**
A card with 0.16 needs one tap. A card with 0.12-0.4 to 0.15 needs five taps: Miftah21 counts them for you. Keep all other cards away then.

### Settings

- **Appearance:** **Light**, **Dark**, or **Follow phone**.
- **Saved vaults:** see below.
- **About:** version, licenses, addresses, and **Copy report info** for a problem report.

### Saved vaults

Miftah21 keeps the vault configuration, encrypted, on this phone. You can rename and delete it in **Settings**, **Saved vaults**. If you
remove the screen lock of the phone, scan the vault again.

Once you unlock them, your saved vaults stay open until you leave Miftah21 or the screen turns off. Then Miftah21 asks for your fingerprint
or screen lock again.

### With BlueWallet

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

### With Nunchuk

1. Miftah21: **Export wallet**, **Vault**. Do it for each card.
2. Nunchuk: add each public key as an **air-gapped** key, then create the wallet.
3. For Miftah21: export the wallet configuration in Nunchuk as **BC-UR2** or **BC-UR2 (legacy)**, then **Scan vault** in Miftah21.
4. To pay: make the transaction in Nunchuk, **Export via QR**, scan it in Miftah21, sign, then **Import via QR** in Nunchuk.

*Signing with a vault worked with a real card with applet 0.16.*

### With Sparrow

Sparrow runs on a computer, and the computer needs a camera. The names of the buttons can change with a new version of Sparrow.

**Single wallet**

1. Miftah21: **Export wallet**, **Single wallet**.
2. Sparrow: **File**, **New Wallet**. Choose **Single Signature HD** and the same script type as in Miftah21, for example **Native Segwit**.
3. Under **Keystores** choose **Watch Only Wallet**. Press the camera button next to the **xpub** field, and scan the QR code from Miftah21.
4. Compare the fingerprint and the path with Miftah21. Then press **Apply**.

**Vault**

1. Miftah21: **Export wallet**, **Vault**. Do it for each card.
2. Sparrow: **File**, **New Wallet**. Choose **Multi Signature HD** and the same script type as in Miftah21. Under **Cosigners** choose how many
   keys there are, and how many must sign.
3. Add the public key of each card under **Keystores**, as in step 3 above. Compare each fingerprint and path with Miftah21. Press **Apply**
   only after the last one.
4. For Miftah21: in the **Settings** of the wallet, press the QR code button next to **Descriptor**, then **Scan vault** in Miftah21.

**To pay, with both kinds**

1. Sparrow: open **Send**, make the payment, and choose **Create Transaction**. Then choose **Finalize Transaction for Signing**.
2. Choose **Show QR**, scan it in Miftah21, and sign.
3. Sparrow: choose **Scan QR** and scan the signed payment. For a vault, do steps 2 and 3 with each card that must sign.
4. Check the payment once more, then choose **Broadcast Transaction**.

Does the payment use more than one coin? Then Miftah21 will probably show the orange box "Amounts not proven", because Sparrow leaves out some
data in the QR code. Read [what it means](#amounts-not-proven) before you sign.

It should work, because Miftah21 and Sparrow use the same open standards (PSBT and BC-UR). Not tried with a real card yet.

[More about Sparrow](TECHNICAL.md#use-it-in-sparrow)

Bitcoin Keeper: see [How Miftah21 works](TECHNICAL.md#use-it-in-bitcoin-keeper). It was not tried with a real card.

### Card versions

Miftah21 shows the applet version on the page **Your card**, after the PIN. The software on a card cannot be updated by Miftah21.

| | 0.12 | 0.16 |
|---|---|---|
| Who made the card | shown after the PIN | shown at once |
| Factory reset | five taps (from 0.12-0.4) | one tap |
| Unlock PIN | the PUK unlocks your **old** PIN. If you forgot it, you need a factory reset | the PUK unlocks the card and you choose a **new** PIN |
| Reset while the PIN is locked | the card may refuse to be set up again. Use the PUK first | no known problem |
| New identity after a seed change | possible up to 0.12-0.5. Miftah21 then compares the fingerprint | no |
| Taproot | the card cannot | not in Miftah21 yet |

0.13 to 0.15 are like 0.12 in most things, and were not tried on a real card. Older than 0.12 is not supported.

### "Another app can read your screen"

Some apps have accessibility access. They can read what Miftah21 shows, press buttons and cover the screen. Password managers and screen
readers may need this. A harmful app can use it too.

Miftah21 shows you the names of these apps on an orange page. Apps that came with your phone are not in the list.

- **You do not know an app in the list:** choose **Open settings** and turn off its access. Then come back.
- **You know all of them:** choose **I know these apps, continue**. The page comes again only when a new app gets the access.

An app can give itself any name. Look at the small text below it too: that is its package name. This page is a warning and not full
protection. It cannot stop such an app.

### Screen readers

**Android 14 and newer:** nothing to do if you use only the screen reader that came with your phone. If another app has accessibility
access too, it is as on Android 8 to 13.

**Android 8 to 13:** every app with accessibility access could read your secrets there. So Miftah21 hides the PIN, PUK, passphrase, seed words,
their keyboards and the public key that you export from all of them. If you need a screen reader, choose **Use a screen reader** at the top of the page. It
counts until you leave Miftah21. Other apps with accessibility access can then read your secrets too.

### Before you give a card away

Remove the seed or do a factory reset. Then read the card again **with another phone or another reader**, and see that it has no seed.
Special hardware between the phone and the card could fake one answer, for example "Seed removed" or "Card reset".

### If something goes wrong

- **The card is not found.** Move it slowly over the back of the phone. Take it out of a wallet with other cards. Check that NFC is on.
- **The card moved too early.** Lift it, then hold it again. Nothing is sent twice by itself. Miftah21 tells you what it knows. Follow the text on the screen.
- **PIN tries are almost gone.** Stop guessing. Find your PUK first.
- **The card is lost or broken.** Import your seed words into a new card. If somebody could have both the card and the PIN, move your
  bitcoin to a new seed.
- **"Something covers part of this screen"** (Android 8 to 11). Wait until the volume bar closes, or close chat bubbles, side panels, screen
  filters and other floating apps. Then touch the page again. The Back button of the phone always works.
- **A problem in the app?** See [For testers](TESTING.md#5-report). Never tell anybody your PIN, PUK or seed words.
