# For testers

> **This is a beta version. Use small amounts only, and keep your seed backup.** The best is a card without bitcoin.

There was no outside security audit. Thank you for helping.

## 1. Download

You need a computer to check the files. Open the [releases](../../../releases) of this repository on it, and download these files of the newest version into one folder:

- `Miftah21-v0.1.0-beta.2.apk`
- `SHA256SUMS.txt`
- `SHA256SUMS.txt.asc`

Never install a Miftah21 that somebody sent you in a chat.

## 2. Check the download

Do steps 1 and 2. Step 3 is extra. If one of them fails, do not install the app.

**First, open a command window in the folder with the three files.**

- Windows: open the folder, click into the address bar at the top, type `powershell`, and press Enter.
- Mac: open the app Terminal, type `cd` and a space, drag the folder into the window, and press Enter.
- Linux: open a terminal in the folder.

### Step 1: is the file complete?

Mac:

```
shasum -a 256 -c SHA256SUMS.txt
```

Linux:

```
sha256sum -c SHA256SUMS.txt
```

It must say `OK`.

Windows:

```
Get-FileHash *.apk | Format-List
Get-Content SHA256SUMS.txt
```

The long number after `Hash` must be the same as the number in `SHA256SUMS.txt`. Capital or small letters do not matter.

### Step 2: is it from SelfCustody21?

You need the free program GnuPG. Windows: [gpg4win.org](https://www.gpg4win.org). Mac: [gpgtools.org](https://gpgtools.org). Linux: it is often
there already. After installing it, open the command window again.

Get the public key of SelfCustody21. You do this only once:

```
gpg --keyserver hkps://keys.openpgp.org --recv-keys 3971B8B0D73022C67B7FC12F7F8A269CEEE7512C
```

If this does not work, open [keys.openpgp.org](https://keys.openpgp.org), search for the same number, download the key, and
import the file with `gpg --import <file>`.

Now check the signature:

```
gpg --verify SHA256SUMS.txt.asc SHA256SUMS.txt
```

It must say `Good signature`, and the line `Primary key fingerprint` must show exactly this (spaces do not matter):

```
3971 B8B0 D730 22C6 7B7F C12F 7F8A 269C EEE7 512C
```

**You see another number too? That is normal.** The output also shows `using RSA key C4A7...`. The signature is made with a signing
subkey, which belongs to the main key. The same number is in the line `Subkey fingerprint`. Do not compare that one. Compare only
the line `Primary key fingerprint`.

The main fingerprint is also on [selfcustody21.com/resources](https://selfcustody21.com/resources). Compare it there too. A
warning that the key is "not certified" is normal. **If anything is different, do not install the app.**

### Step 3: the certificate of the app

This step is for people who have the Android SDK. Without it, steps 1 and 2 are enough.

```
apksigner verify --print-certs Miftah21-v0.1.0-beta.2.apk
```

The line `certificate SHA-256 digest` must show exactly this, in every version:

```
80ab43d5bf1281bd93d1632784800ece879b11f0d00ca5eb9310b2ed1eb40592
```

For experts: you can also build the app yourself and compare it with the download, see [Check the app file](REPRODUCIBLE-BUILD.md).

## 3. Install

1. Copy the APK to your phone and open it.
2. Android asks if you allow installing apps from this source. Allow it, and turn it off again afterwards.
3. Open Miftah21 and read the beta notice.

A newer version installs over the old one and keeps your saved vaults. If Android says that the app cannot be installed over the
old one, stop and report it. Do not uninstall first.

## 4. What to test

Start with a card without bitcoin, or with a seed that you can lose. **Remove seed and Factory reset erase your card.**

- Does your phone find the card quickly? In which place?
- Set up card, Import seed, Change PIN, Card name
- Export wallet to your wallet app. Is the master fingerprint the same?
- Verify address: your own address, and one that is not yours. With a saved vault too
- Sign a payment with a very small amount. Look at "Change checked", and open "More details" before and after signing
- Scan the QR codes of your wallet app. If it has more than one QR type, try each. Which one works, which one does not?
- Move the card away too early. Is the message clear, and are you still on the same page?
- Dark mode, large text, and a small screen
- Is any text hard to understand?

Most useful are things that nobody tried yet: applet 0.13 to 0.15, other cards, Sparrow, Bitcoin Keeper, and phones of other brands.
What was already tried is in [Tested cards](../README.md#tested-cards).

## 5. Report

1. In Miftah21 open **Settings**, **About**, and tap **Copy report info**. It copies only the app version, the Android version, the
   phone model and the card version.
2. Open an issue here, choose **Problem** or **Idea**, and paste it.
3. Did you test another card? Tell us too: the chip, the applet version, the app version, and what worked.

**Never post a PIN, PUK, seed, passphrase, xpub, full address, or photos that show them.** Nobody from SelfCustody21 will ever ask
for them.

**A security problem?** Not in an issue. Use the private contact in [SECURITY.md](../SECURITY.md).
