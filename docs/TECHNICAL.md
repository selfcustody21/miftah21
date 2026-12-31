# How Miftah21 works

For developers and for readers who want every detail. How to use the app is in the [user guide](USER-GUIDE.md).

"Worked on a real card" means that a person tried it with a test version. The cards and versions are in
[Tested cards](../README.md#tested-cards). Everything else is only tested on a computer and in an emulator, with a
made-up card. There was no outside security audit.

## What is stored

Only the appearance (Light, Dark or Follow phone), that the beta notice was read, the package names of the apps for which you pressed
"I know these apps, continue" (see [Other apps on the same phone](#other-apps-on-the-same-phone)), and
[saved vaults](#saved-vaults) if you want them. Android's backup and its move to a new phone are off for Miftah21.

**Memory:** a PIN, PUK, seed or passphrase is kept in arrays that are wiped after use, and when the app goes to the background.
The card library makes plain copies of a command before it encrypts it. For commands with a PIN, a PUK or a seed, Miftah21 wipes them right
after sending. This is best effort: Android and the encryption can keep short-lived copies that no app can wipe.

**Clipboard:** "Copy report info" in About is the only thing that Miftah21 ever copies. It has the app version, the Android
version, the phone model and the version of the last card that was read. "Paste address" is the only thing that Miftah21 ever reads
from it, and only when you press it. (The debug version for developers also copies the time of each step of a tap, and how many
parts of the last QR code were used. The release does not have this.)

## Permissions

| Permission | Why |
|---|---|
| NFC | to talk to the card |
| Camera | to scan QR codes. Android asks you when you open the scanner |
| Hide overlay windows | from Android 12, Android hides the windows of other apps over Miftah21, except those of apps with accessibility access. It gives access to nothing, and Android asks no question |

No internet, Bluetooth, location or storage. The build stops if any other permission is added, also by a library.

## Other apps on the same phone

**Windows on top.** From Android 12, Android hides the windows of other apps while Miftah21 is open, except those of apps with accessibility access. Android 8 to 11 cannot do that. There
Android tells Miftah21 with each touch if something covers the page, but not what it is.

- **Every page, except where a name is typed:** the touch is ignored if anything covers any part of the page, also if the touched place is
  free. An orange text says why. It goes away with the next touch that nothing covers. The volume bar of the phone counts too, for about three
  seconds. The Back button and the Back gesture always work.
- **The pages for the card name and the vault name have a weaker rule.** Only a touch on the covered place is ignored. The phone's own copy
  and paste bar and the drop at the cursor give the same signal on some versions, and with the strict rule nobody could save a name.
  So there another app can cover the rest of the page without a warning. These pages have nothing but the name: no keys, no box to tick, no
  secret, no address and no payment. The public keys of a vault and their tick are on the page before. A test checks this.
- **What stays open:** ignoring touches does not remove the window. It can still hide something or show you something false. Windows of
  apps with accessibility access give no signal, and they are not hidden from Android 12 on either. No app can change that.
- Tested on emulators with Android 8.0, 8.1, 9 and 11. Android 10 was not tested.

**Accessibility access.** Such an app can read the page, for example a screen reader for blind people, but also a harmful app.

- **A warning, on every Android version.** Miftah21 looks for such apps when it opens, when it comes back to the front, and at once when an app
  gets the access. If one did not come with the phone, an orange page shows the names of all of them, before any other page. Only a
  running command to the card is finished first. The step behind the page stays, and no card is read there.
- **It is only a warning, not a protection.** The app keeps its access, and it could press "I know these apps, continue" itself.
- After "continue", the page comes again only for a new app. Miftah21 knows an app by its package name. So an update is not a new app, and
  the same name from another package is. If you remove an app and install another one with the same package name, there is no new warning.
- **What counts:** Android says if an app came with the phone. There is no warning for those, such as TalkBack on many phones. What a service
  says about itself does not count, for example that it is a tool for blind people.
- **How:** Android's list of running services, and Android's setting with all enabled ones, because older phones leave some services out of
  the list. This needs no permission and no entry to see other apps. If Android tells only the package name, the app is shown too.
- Names of apps are untrusted. Hidden characters are removed, and only 40 characters are shown. The package name is below in small text.
- Tested on emulators with Android 9, 11, 13 and 16.

What such an app can read:

- **Android 14 and newer, only apps of the phone have the access:** Miftah21 marks secrets as sensitive. Android then gives them only to
  services that say about themselves that they are a tool for people with disabilities. Android believes what a service says.
- **Android 14 and newer, another app has the access too:** what it says about itself is no proof. So Miftah21 hides the secrets, as on
  Android 8 to 13. The mark stays also after you allowed reading. Right after a change, Android can need a moment to say if an app came
  with the phone. Until then, secrets are hidden.
- **Android 8 to 13:** the mark does nothing. So Miftah21 hides from all of them: the PIN, the PUK, the passphrase, the seed words, the suggested
  words, the public key that you export, and the keys of the keyboards for them. While such an app is on, the button **Use a screen reader** is at the top of these pages.
  After a warning, the user can allow reading. The answer is not saved, and is forgotten when the app is left.
- **What stays open:** after the user allowed it, every app with accessibility access can read these secrets. Some of
  these apps can also press buttons, so a harmful one could press this button itself. On every version they can read what is not secret:
  addresses, amounts, names and the public keys of a vault.
- Tested on emulators with Android 9, 11, 13 and 16, not with a real screen reader.

## Colors

- Green with a check mark: the card itself confirmed it. For an address of a vault, the vault must also be saved, or its keys confirmed by you. Also one line of text, "Change checked", when Miftah21 proved every change address.
- Orange with an "i": something unusual that you should read. Buttons and icons are orange too.
- Red with a warning sign: danger only. For example a fake card, something false or changed, a secret in a QR code, a PIN try
  that is gone, or money that would be lost.
- Neutral (gray): everything normal. Information, next steps, typing mistakes, and normal situations that cannot go on, such as
  another wallet or a damaged QR code. Miftah21 refuses them just the same.
- Green is never on the same screen as a red warning. Only the line "Change checked" can be: a high fee keeps its red box above it. (The menu "Danger zone" is only a title, not a warning.)

## When a card is not found

- Some phones stop looking for NFC cards while the camera is open, and Android does not tell the app when it stops
  or forgets. So Miftah21 asks Android for cards again on every tap screen, and keeps asking while it waits.
- After 15 seconds without a card, Miftah21 shows help.
- When a tap breaks, Miftah21 waits until the card is lifted. It does not read the same card again and again.
- One command to the card may take up to 20 seconds, for older and slower cards. Each key is read only once in a tap.
- If a card is found but not used, Miftah21 says why.

An emulator has no NFC. `TapScreensOnEmulator` goes through the real app to every tap screen, with a made-up card and
a made-up NFC chip that follows Android's rules. The emulator's camera must show a published SeedQR. With `-e names 1`
it checks the two name fields with the real keyboard. With `-e covered 1` it touches pages while the volume bar covers a part of them, and
with `-e access 1` it gives another app accessibility access. With `-e secrets 1` it reads all pages with secrets like an app with accessibility access.

## Set up card

*Worked on real cards with applet 0.12-0.5 and 0.16.*

For a new card. You choose a PIN of 4 to 16 characters and type it twice. Miftah21 makes the PUK: 12 random
characters, without ones that look alike. It is shown before anything is sent, and you type it back from your
paper. The hyphens on that screen are only drawn, so that it is easier to read. They are not part of the PUK. **Keep the PUK away from the card.** Both get 5 tries.

- The PIN and PUK are sent once, encrypted, and only to the card from the first tap.
- It says "Card set up" only when the card reports that it is set up and accepts the new PIN.
- You can also give the card a name, or skip it. It is saved in the same tap, after the PIN is checked, and called
  saved only when the card gives it back. If that fails, the card is still set up, and nothing is sent again. You can
  add the name later in "Card name". *This worked on a real card with applet 0.16.*
- If the answer is lost, Miftah21 only reads the card. A second try is always your choice.
- **A card that looks new can refuse set up**, for example after an earlier setup was cut off. Each refusal can
  use a hidden PIN try, so Miftah21 does not send it to that card again while the app is open. On 0.12-0.4 to 0.15
  it offers the five-tap reset, which may repair the card.

## Import seed

*Importing a seed worked on real cards with applet 0.12-0.5 (a scanned QR code with a passphrase) and 0.16.*

For a card that is set up and has no seed. Type 12 or 24 English BIP39 words with Miftah21's own keyboard. Miftah21
suggests words from the official list, checks the checksum, and never guesses or repairs a word.

Or scan a seed QR code: SeedQR, CompactSeedQR or the plain words. Miftah21 finds out by itself if it has 12 or 24
words, and shows them so you can check them.

- Android asks for the camera only when you open the scanner. If you say no, you can still type the words.
- No picture is saved. The camera closes right after the scan, when you leave the screen, and when the app goes to
  the background. Miftah21 never shows or keeps what another QR code says.

- **Passphrase:** optional, typed twice. An empty box never means "no passphrase": for that there is a button of its own. Only English letters, numbers and symbols, up to 100 characters. If yours
  has other characters, do not import it here. A wrong passphrase opens a different wallet.
- **Master fingerprint:** compare it with your backup before the import. If you have never written it down, write
  it down now.
- A card whose certificate does not match it gets no seed. If the maker is not known, or the check could not be finished, Miftah21 asks once
  if you know who made the card. The answer counts only for this card, this import and this result. The certificate is always checked again
  in the last tap, before the seed is sent. If this tap finds something else than what you answered, it stops and asks then. So a seed goes
  only into a card that was verified since the app was opened, or after your "Yes".
- The seed is sent once, encrypted, and only to the card from the first tap, after the right PIN.
- It says "Seed imported" only when the card itself gives the same master fingerprint. If it gives another one:
  **do not use this card.** Miftah21 offers to remove that seed.
- If the answer is lost, Miftah21 only reads the card, then asks for the PIN to compare the fingerprint. Versions
  0.12-0.1 to 0.12-0.5 can get a new identity from the seed, so there only the fingerprint counts.
- The words, passphrase and seed are kept only in memory, and wiped when you finish or leave the app.

## Is it a genuine Satochip card?

A card maker can put a certificate on a card before its first setup. Miftah21 checks it without the internet, and also
checks that it belongs to the very card that Miftah21 has the encrypted connection with. So a fake card cannot pass by
asking a genuine card for the answer.

| Miftah21 shows | Meaning |
|---|---|
| **Verified by Satochip** (green) | Satochip signed this card's key |
| **Maker not known to Miftah21** | The card has a certificate, but Miftah21 cannot tell who made the card. Normal for a DIY card or a card from another maker. Bought as an original Satochip? Contact Satochip. It can also be a newer card than this version knows. The name in it is not shown, because anyone can write any name |
| **No certificate** | Normal for a DIY card. Bought as an original Satochip? Contact Satochip. It is also normal for cards with an old applet version: up to 0.12-0.4 they cannot have one |
| **This card cannot be used with Miftah21** (red) | It belongs to another card, or it claims a maker that Miftah21 knows and the signature is false. It may be a fake card |
| **Not checked** | The card did not answer everything. **Check again** offers another tap |

A card from an unknown maker or without a certificate is normal, for example a DIY card. So only the card page explains it, and Miftah21
asks one question before a seed goes in, also when the check could not be finished. Other screens say nothing about it.

**A red card** can only be unlocked and emptied: enter PIN, unlock PIN, remove seed and factory reset. Import, export, verify
address, sign, change PIN and card name are not possible. If only a later tap finds it out, that tap stops before
it sends or shows anything of the task. From applet 0.16 on, not even the PIN is sent then. Older cards answer only after the PIN.

A new card can be set up, because it can be checked only right after the setup. Miftah21 refuses the setup only when it already found out,
since the app was opened, that this card is red.

**When it is checked.** A card without a PIN does not answer, so a new card is checked right after the setup, in the same tap. A finished
check is not repeated until the app is closed. It counts only for the card that signs the encrypted connection with the same key. It is
checked again when it was not finished, when it is another card, and in every import. A red card is also remembered after a seed was removed
or the card was reset. Nothing of this is saved.

A certificate that cannot be read at all counts as "Maker not known to Miftah21".

The makers that Miftah21 knows are in one list, `KnownMakers.kt`: a name and a public certificate. A new maker needs only a
new entry there. Now it has only Satochip. The tests prove it with a second, made-up maker. The release build stops if a
test certificate is inside the app.

## Export wallet

*Worked on real cards with applet 0.12-0.5 and 0.16, with BlueWallet. A key for a vault worked with Nunchuk.*

Miftah21 reads the extended public key (xpub) from the card. A wallet app needs it to show your balance
and to create addresses. The xpub shows your full balance and history, but it cannot spend. It is not the private key, which never
leaves the card. It is hidden until you tap **Show public key (xpub)**.

The QR code and the text are always the same:

```
[fingerprint/path]xpub...
```

- It is always a normal `xpub`, never a `ypub` or `zpub`.
- The fingerprint is in small letters.
- It is one QR code with plain text. Nothing is animated.

| Wallet | Path |
|---|---|
| Single, Native SegWit | `m/84'/0'/0'` |
| Single, Nested SegWit | `m/49'/0'/0'` |
| Single, Legacy | `m/44'/0'/0'` |
| Multisig, Native SegWit | `m/48'/0'/0'/2'` |
| Multisig, Nested SegWit | `m/48'/0'/0'/1'` |

A **custom path** can have at most 8 steps: every address needs 2 more, and the card allows 10. Miftah21 finds single wallets only at the
standard paths. So it cannot verify addresses or sign payments of a single wallet with another path, and says so on the page.

Taproot is not available yet. Applets below v0.14 cannot sign Taproot. It is planned for a later version, for
cards with applet 0.16-0.1 or newer. Until then, Miftah21 keeps it off for every card.

The key is forgotten when you leave the screen or when the app goes to the background.

### Use it in BlueWallet

Checked in BlueWallet's code (commit `aa6a8f6b`).

- **Single wallet.** Import the QR code from Miftah21 as a new wallet. It becomes a watch-only wallet. To send from it, open
  the wallet's settings and turn on **Use with Hardware Wallet**.
- **Multisig.** Create a **Multisig Vault** and import the QR code from Miftah21 as one of the vault keys. Choose the same
  address type as in Miftah21.

Check that the fingerprint is the same as in Miftah21. Without it BlueWallet writes `00000000` into payments, and Miftah21
refuses them.

### Use it in Nunchuk

Add the card's key as an air-gapped key.

### Use it in Sparrow

The text was checked with the code of Sparrow 2.5.7 and with its newest code of December 2026.

1. In Sparrow choose **File**, then **New Wallet**.
2. Choose the same policy and script type as in Miftah21: **Single Signature HD** or
   **Multi Signature HD**, and for example **Native Segwit**. Sparrow does not warn you in every version if they are different.
3. Under **Keystores** choose **Watch Only Wallet**.
4. Press the camera button next to the xpub field and scan the QR code from Miftah21.
5. Check that the fingerprint and the path are the same as in Miftah21. Then press **Apply**.

### Use it in Bitcoin Keeper

The text was checked with the code of Bitcoin Keeper 2.5.13. This version reads only these three types:

- Single, Native SegWit
- Multisig, Native SegWit
- Taproot, which Miftah21 does not export yet

Do not use **Multisig, Nested SegWit** with this version: it would be saved as the wrong type.

1. In Keeper add a new key and choose **SeedSigner**, because it reads the same kind of QR code.
2. Choose **Singlesig** or **Multisig**, the same as in Miftah21, and scan the QR code.
3. Check that the fingerprint is the same as in Miftah21, and finish.
4. To sign with Miftah21 by QR code, leave the device type at **SeedSigner**. To sign with the card in Keeper itself, over NFC,
   change it to **Satochip** in the key's settings.

## Verify address

*Checking addresses worked on real cards with applet 0.16. Which kinds of address were tried was not written down.*

Checks that an address belongs to your card or your vault, before money is sent to it. A hacked wallet app could show you an
address of somebody else. Miftah21 calculates your addresses itself.

1. Scan the QR code of the address (also a `bitcoin:` link), type it, or paste it.
2. Miftah21 finds out where to look. Saved vaults are searched first, on the phone, after you unlock them. The kind of address shows
   if a single wallet of the card can have it.
3. Enter your PIN and tap the card. The card is only read. A vault is right only when the card proves that it has one of its keys.
4. Miftah21 compares the whole address with the first 100 receive and the first 100 change addresses.

- **Found in a saved vault:** the page says "This is not finished yet". It is never green before the tap.
- **Not found:** Miftah21 lists what it checked. You can scan your vault, search further, or change the account number. You do not
  need to enter the address again.
- **Paste address** reads the clipboard only when you press it. Only a right address is kept.
- **Choose the wallet myself** is the older way: first the wallet, then the address.
- If the card moves away too early, you stay on the same page with the same address. Lift the card, then tap again.
- **Green, "This address belongs to your card":** with the type, receive or change, the number and the path. A change
  address also gets a warning, because you should not give it to others.
- **"Not found in the first 100 addresses":** Miftah21 is not sure. You can search further, or use another account
  number. The address can still be yours.
- The address decides the type: Native SegWit (`bc1q...`), Nested SegWit (`3...`) or Legacy (`1...`). Taproot is not
  available yet. Test network addresses and addresses with a wrong character are refused.
- A link can also offer another way to pay. Miftah21 says so, because it checks only the address itself.
- The address and the key are forgotten when you leave the screen or the app.

### In a multisig vault

*Worked on a real card. Not every applet version and wallet app was tried.*

An address of a vault is made from the keys of all signers, so Miftah21 needs the vault configuration first.

1. **Scan vault:** show the vault configuration as a QR code in your wallet app. It may be animated. A saved vault needs no scan.
2. **Compare every key with your own vault backup.** A hacked wallet app could show a false vault. The fingerprint and
   path can be copied, so compare the whole keys too (**Show whole keys**).
3. Check the address, enter your PIN and tap the card.

- The key from the card must be exactly one of the keys in the vault: fingerprint, path and xpub. If not, Miftah21
  says "Your card is not part of this vault". It says the same if another key only claims to be from your card.
- **A false vault can have a real key of your card.** The card then proves its own key, but the other keys are of somebody else. Only your
  backup can tell. So for a scanned vault that is not saved, Miftah21 shows the whole public keys and a box: "I compared all public
  keys with my backup". It is never ticked in advance. It counts for this one scan, and is forgotten with the vault.
- **Green, "This address belongs to this vault, and your card is one of its keys":** the vault is saved, or you ticked the box. Saving is not
  needed for green.
- **Orange:** the address matches the vault, but nobody confirmed its keys. You can go on without the tick.
- **An orange note about the same master fingerprint with another path:** a saved vault has a key of the same seed at another path. It can be
  a second vault of yours, so nothing is blocked. The note stays, with or without the tick.
- The vault is only in memory. It is forgotten when you go back or leave the app, unless you save it.

What Miftah21 can read:

| Part | Accepted |
|---|---|
| Script | `wsh(...)`, `sh(wsh(...))`, `sh(...)` |
| Keys | `multi` and `sortedmulti`, up to 20 keys (15 for `sh`) |
| Each key | `[fingerprint/path]xpub...`, the path with at most 8 steps |
| After each key | nothing, `/<0;1>/*`, `/{0,1}/*` or `/**`, the same for all keys |
| Around it | the text alone, or `addwallet name&...` |
| Checksum | checked when there is one |

Anything else is refused, also when only one part is unknown or missing.

**Long paths:** every address needs 2 steps more than the path of its key, and a Satochip card allows 10. So with more than 8 steps a card could
never sign, and such a vault is refused. An older version could still save one. That file still opens, and the vault can be seen, renamed
and deleted. But its addresses are never green, and Miftah21 does not sign its payments.

- **BlueWallet** (checked in its code, commit `aa6a8f6b`): "Export Coordination Setup", which is an animated QR code.
- **Nunchuk** (checked in the code of libnunchuk, commit `a1551de7`): "BC-UR2" and "BC-UR2 (legacy)", both animated.
- **Sparrow** (checked in its code): "Show as QR code", which is an animated QR code, and the export for Specter DIY.
- **Bitcoin Keeper** (checked in the code of 2.5.13): the QR code of the wallet configuration as text.

#### Setup text

BlueWallet, Nunchuk's "BC-UR2 (legacy)" and many signing devices use a text with `Name`, `Policy`, `Format`, `Derivation` and one
`FINGERPRINT: xpub` line for each key. Miftah21 reads it from an animated `ur:bytes` code or as a plain text QR code, and
makes the same vault from it as from a descriptor.

- One `Derivation` before the first key for all keys, or one before each key.
- BlueWallet writes a path that is different in a comment, `# derivation: m/...`. It is only for the key directly after it, and
  wins over the shared `Derivation`. With another field between them, or together with a `Derivation` for each key, the text is refused.
  All other comments are ignored.
- Keys are `xpub`, or `Zpub` with `P2WSH`, or `Ypub` with `P2SH-P2WSH`. Miftah21 checks a `Zpub` or `Ypub` and turns it into the
  same key as `xpub`. Any other combination is refused.
- BlueWallet's backup of the whole wallet looks almost the same, but has `seed:` lines. Miftah21 refuses it with a red warning,
  also when it expects a payment.
- The keys are sorted, receive addresses are at `/0/*` and change addresses at `/1/*`.
- `Format`: `P2WSH`, `P2WSH-P2SH` (or `P2SH-P2WSH`) and `P2SH`.
- Upper and lower case, comments (`#`), empty lines and Windows line endings are fine.
- Refused, each with a reason: `Sorted: false`, a missing or repeated field, another number of keys than `Policy` says, a
  repeated key, private keys, test network keys and unknown formats. Miftah21 never fills in what is missing.

#### QR code types

Miftah21 finds out the type by itself, for vaults and for payments.

| Type | Looks like | Payment | Vault | Signed payment |
|---|---|---|---|---|
| BC-UR version 2 | `ur:crypto-psbt/...` | yes | yes | yes |
| BBQr | `B$...` | yes | yes | yes |
| BC-UR version 1 | `ur:bytes/1of5/...` | yes | yes | yes |
| Text in parts | `p1of5 ...` | yes | yes | yes |
| One code, text | Base64, or the vault as text | yes | yes | only if it is small |
| One code, hex | | yes | no | only if it is small |

Miftah21 shows the signed payment in the same type that you scanned. **Other QR type** offers the others.

**What was really tried:** BC-UR version 2 worked with the real BlueWallet and Nunchuk apps. One published BBQr scan is in the tests.
Everything else was tested only with codes that the tests made themselves.

For a vault, the content is `ur:crypto-output`, or a descriptor or setup text in any of these types. What is inside decides: a
transaction is not taken for a vault. The library [Hummingbird](../third_party/README.md) puts the parts of BC-UR together. The
screen shows how many parts are read. Then the result goes through the same strict checks as a plain text QR code.

| Limit for a vault | |
|---|---|
| Whole code | 16 KB (20 keys need about 4 KB) |
| Parts | 512 |

- A picture that is damaged or read wrong is ignored, and the scan goes on. If mixed parts of BC-UR give a wrong content, Miftah21
  puts it together again from the plain parts only.
- Parts of different codes or types are never mixed. After 5 changes Miftah21 stops and says why.
- BBQr and text in parts have no checksum. So Miftah21 wants to see every part twice, and both must be the same.
- Packed data (BBQr) stops at the limit, so a small code cannot fill the memory.
- All parts are forgotten when the camera closes.
- If a reader or a library fails on what is in a code, Miftah21 says that the code cannot be used. The tests try thousands of
  damaged and random codes of every kind: vaults, payments, addresses, seeds and plain texts.
- A code with a private key or a seed is refused.
- If a dense code is not clear after some seconds, Miftah21 gives a hint.

The tests make the codes with Sparrow's own library, in the same steps and the same three sizes as Sparrow. They were not
made by the Sparrow app itself.

The tests use the official examples of BIP32, BIP49, BIP67, BIP84, BIP129, BIP173, BIP350, BIP380 and
BIP383, and addresses calculated by a separate program.

### Saved vaults

*Saving a vault worked with real cards with applet 0.16, and an update of the app kept the saved vaults.*

Saving is your choice, and off until you ask for it.

- After the card proved that it is part of the vault, and you ticked that you compared its public keys, **Save this vault** keeps the vault configuration and a name on this
  phone. Never a PIN, PUK, seed, passphrase or card name.
- The name can be in any language, up to 30 characters. If the QR code has a name, it is filled in and you can change it.
- A saved vault shows the full balance and history. It cannot spend. It is not a backup.
- It is encrypted (AES-256-GCM) with a key that Android keeps in the security hardware of the phone, when the phone has
  it. Android gives this key only just after you unlock with your fingerprint or screen lock. Without a screen lock,
  nothing can be saved.
- Before an old file is replaced, Miftah21 reads the new one back completely. If that does not work, the old file stays.
- Two names that look the same count as the same name. Characters that nobody can see are left out. Letters of different alphabets that
  look alike, such as a Latin and a Cyrillic "a", still count as different.
- If the answer to Android's unlock question takes longer than two minutes, it does not count. The time also runs while the phone sleeps.
- If anything in the file was changed, Miftah21 refuses all of it. It is not part of backups or moving to a new phone.
- Miftah21 finds the right one by itself, from the address or the payment.
  The card must still prove its key each time.
- A scanned vault that has the name or a key of a saved one, but is different, gets a red warning with the differences.
  Then a matching address is never green, also with the tick. It is also not green while the saved vaults are locked, because then Miftah21 cannot
  compare.
  A saved vault is never replaced.
- **Settings > Saved vaults:** view, rename and delete. Deleting removes it only from this phone.
- Removing the screen lock of the phone destroys the key. Then scan your vault again.
- Limit: Miftah21 cannot notice if somebody who fully controls the phone puts back an older file that Miftah21 itself wrote.

## Sign payment

*Worked on real cards: a BlueWallet single wallet (applet 0.12 and 0.16) and a Nunchuk vault (applet 0.16). A vault payment without the vault worked too.
Not tried with the real Sparrow and Bitcoin Keeper apps.* Try it first with a very small amount.

Miftah21 signs a payment that a wallet app made (a PSBT, version 0).

**Steps.**

1. Open **Sign payment** and scan the QR code from your wallet app.
2. Single wallet: enter the PIN and tap once, so Miftah21 can read the wallet's public key. Nothing is signed. Miftah21
   remembers this key until the app goes to the background, and skips this tap for the same card.
   Vault: Miftah21 always asks for your screen lock first when vaults are saved, also when nothing in the payment comes back to you. It finds the right saved vault by itself, from the public keys and scripts in the
   payment. No question, and no choice between vaults that do not fit. Its name is on the next page.
   No saved vault fits: scan the vault (recommended), or continue without it. For a scanned vault you can tick that you compared its keys.
   Without the tick, the change gets an orange note instead of "Change checked".
   Signing without the vault is possible only after Miftah21 compared exactly this payment with all saved vaults, and none fits. If you
   stop this search, go back or leave the app, it starts again. Until then the page says **Compare with saved vaults**.
   While saved vaults are locked, there is no signing without the vault. If the phone cannot open them any more, you can delete them there.
   After a vault was refused for this payment, also because it only looks like a saved one, "Continue without it" is not offered again, and
   the reason stays on the page.
3. Check the payment, all on one page: every address with its amount, the fee, one line about your change, and every warning.
   **More details** has the rest: the change addresses with their amounts, the fee rate, the vault rule, who signed, inputs, outputs
   with paths, totals, and the transaction ID.
4. Choose **Sign with card**, enter the PIN and tap. Hold the card still.
5. The next page shows, from top to bottom: the result, one block with the payment, the notes, **More details**, and the QR code. Scan it with your wallet app. Check the address and amount there once more.

**Without the vault** Miftah21 cannot prove what comes back to you. So all money is shown as money that leaves, also your change. The
card must still prove that it has every key that the payment says is from this card.

Miftah21 then compares all inputs: the rule, the type, and the fingerprint and path of every key must be the same, and two inputs at the same place
must have the same script. If not, the payment is refused. But the wallet app writes these names, so they are no proof. With two or more
inputs an orange note says so. Under **More details** only signers are shown that are the same in every input.

**A payment that looks like it is from a saved vault but has another key** is refused with a red warning. With exactly the same keys and
only another rule or type, it is refused too, but Miftah21 says how to save it first if it is a second vault of yours.

**"Change checked"** has a check mark only when Miftah21 made every change address itself, from the card's public key or the vault. After
signing, it is from the signed payment, and only when that was compared. If one change address is not proven, there is no check mark, and
that address stays on the page as money that leaves. If nothing leaves, all addresses stay on the page.

**Fee rate:** `1.0 sat/vB` is exact. `≈ 1.2 sat/vB` is rounded, or the size is estimated. Before the last signature, the size is always
estimated, because a signature can have 71 or 72 bytes. The warning about a high fee uses the exact fee, not the short number.

**Never only under More details:** a high fee, an address that Miftah21 cannot prove is yours, and a time that delays the payment. With
more than one receiver, all addresses and amounts are on the page.

**Transaction ID:** it is final before signing when all inputs are SegWit. With a Legacy input it still changes with the signatures,
and Miftah21 says so instead of showing one.

**Time lock:** the phone is offline, so for a block number Miftah21 guesses the newest block from the date.

The signed payment is only in memory. It is gone when you leave Miftah21, also when the screen goes off.

A red card or a card with 2FA is refused before the scan.

**Reading.** From every [QR code type](#qr-code-types). Miftah21 believes nothing that the wallet app says about the payment.

| Limit | |
|---|---|
| Whole payment | 128 KB |
| Parts | 1,024 |
| Inputs and outputs | 100 of each |

- Every length must fit, no entry may come twice, and nothing may follow the end. No input twice, and no amount above
  21 million bitcoin.
- Entries that Miftah21 does not know stay exactly as they are. Entries that change what a signature means are refused:
  PSBT version 2, Taproot, MuSig2, silent payments, signed messages and proofs of reserves.
- The tests use all the examples of BIP174.
- The QR library's normal reader misses about 1 of 60 codes, also in a perfect picture. Then Miftah21 uses the library's
  second reader. In the tests it read all of them.

**Checking.** The card signs whatever it gets, so the app must find out what a payment really does:

| Check | Rule |
|---|---|
| Wallet | The keys come from the card, or from the vault that you scanned or saved. Never from the payment. Every input must be from that one wallet. If you continue without the vault, nothing counts as yours, see above. Paths of other coins and Taproot paths are refused, also without the vault, and once more before a key is read from the card. |
| Amounts | When the full previous payment is there, its hash must fit. Legacy always needs it. With more than one SegWit input and no full previous payments, the orange box "Amounts not proven" says that you must sign this payment only once. You must confirm this before you can sign. |
| Same input again | Miftah21 remembers the inputs it signed and their amounts, only in memory, until Android ends the app. The same input with another amount is refused. |
| Change | The address is calculated from the wallet's keys. When the payment says "this wallet" and the address is different, it is refused. |
| Far addresses | An own address with a number of 100,000 or more gets the orange box "Unusual address", with its number and path. Only for addresses that Miftah21 calculated itself. |
| Other accounts | An output that claims another account of the same card counts as money that leaves, with a note that Miftah21 cannot prove it. |
| Outputs | Only normal addresses, including Taproot, and data without money. |
| Fee | A warning above 10% of the money that leaves, or above 500 sats/vB. When nothing leaves, it is 10% of the money that moves. |
| Signature type | Only SIGHASH_ALL. |
| Other signers | Their signatures in the payment must be right. |

**Double check.** "Sign" makes an exact copy of what was on the screen. The hashes for the card come only from this copy.
After signing, the app

1. checks every signature with the card's public key,
2. puts the signatures in, makes the QR parts, and reads them again like a new scan,
3. compares inputs, addresses, amounts, change, fee, lock time and sequence with the copy,
4. checks that nothing else changed, byte for byte.

If anything is different there is no QR code. This finds a wrong card, damaged data and mistakes in the app. It cannot
protect against a hacked phone, and it cannot know if an address really belongs to the person you want to pay.

The page then lists what was compared, with a check mark only for what was really compared and is the same.

**At the card.** After the PIN, the card must first prove every key that is said to be from it, also when a vault has several: same
fingerprint, path and extended key. A card that gives the same key for two paths is refused. Only then it gets the first hash. Every signature is checked at once, and the first false one stops
everything. A signature in the form that Bitcoin nodes do not accept ("high S") is changed to the accepted form. A lost
card is never asked again by itself: signing changes nothing on the card, so you enter the PIN and tap again.

| Card | |
|---|---|
| Applet 0.12, 0.15 and 0.16 | Same signing command. 0.12 and 0.16 worked on real cards, 0.15 only with a made-up card |
| Card with 2FA | Refused before the first hash |

The tests use the examples of BIP143 and BIP174, and 18 payments made with Sparrow's own library. For these a second
program, which shares no code with Miftah21, calculated the hashes, addresses and fees. Another test changes every single
byte of a signed payment, and every change is found.

Signed payments were compared too, 45 of them in all script types: the second program agreed with every hash, address, fee and
signature. Sparrow's library completed the 36 from single wallets and `sortedmulti` vaults. It cannot check the 9 from `multi`
vaults, because it always sorts the keys.

**Two devices.** The wallet app must be on another phone or computer than Miftah21, because each app scans the other's screen.
So BlueWallet, Nunchuk or Bitcoin Keeper needs a second phone. The signed payment is also gone when Miftah21 goes to the background.
The opening screen then says so, until your next step. Nothing about the payment is kept for this text.

**With BlueWallet** (a single wallet worked with the real app, a vault is only checked in its code). For a single wallet, **Use with Hardware Wallet** must be on in the
wallet's settings. Create the transaction, sign in Miftah21, then scan the signed one with **Scan Signed Transaction**. A single
SegWit wallet leaves out the full previous payments, so with more than one input Miftah21 shows the orange box about
amounts. A vault sends them. If BlueWallet does not know a fingerprint (`00000000`), Miftah21 refuses the payment: export the
wallet again from Miftah21. BlueWallet's settings for the old UR version 1 and for BBQr can stay off. With them on it was not tried.

**With Nunchuk** (a vault worked with the real app). Add the card's key as an air-gapped key. In the transaction choose
**Export via QR**, sign in Miftah21, then **Import via QR**. Nunchuk normally sends the full previous payments, so Miftah21 can prove
the amounts. This worked with BC-UR. Miftah21 also reads and shows BBQr, but that was not tried with the real app.

**With Sparrow.** Both kinds of wallet from [Export wallet](#export-wallet) work the same way: create the transaction,
**Finalize**, **Show QR**, sign in Miftah21, then **Scan QR**.

**With Bitcoin Keeper.** The key must be added as **SeedSigner**. Keeper leaves out the full previous payments, so with more
than one input Miftah21 shows the orange box "Amounts not proven".

## Change PIN

*Worked on a real card with applet 0.16.*

Type the PIN you have now, then the new PIN twice. The PUK stays the same.

- Both PINs are sent once, encrypted, and only to the card from the first tap. A wrong old PIN uses one try.
- It says "PIN changed" only when the card accepts the new PIN and Miftah21 could read the card with it. If the card moved away before that,
  it says that it is not sure, and you check the PIN with a new tap. It is the same after unlocking with a new PIN.
- If the answer is lost, nothing is sent again. The next tap only reads the tries left. Miftah21 shows them first,
  because then either PIN may be the right one. With only one or two tries left, do not guess: have your PUK ready.

## Unlock PIN

*Worked on a real card with applet 0.16. The other way, for 0.15 and older, is not tested on a real card yet.*

Too many wrong PINs lock the card. The PUK from your setup can unlock it.

- **Cards with 0.16-0.1 or newer:** the PUK unlocks the card, and you choose a new PIN in the same step.
- **Cards with 0.15 or older:** the PUK only unlocks your old PIN. If you forgot it, unlocking does not help you get
  in. You then need a factory reset and your seed phrase.
- **0.16-0.0** was a test version. Miftah21 cannot tell which format it wants, and a wrong one could use a PUK try, so
  it does not send a PUK to it.

You say who made the PUK, and Miftah21 never guesses:

- **Miftah21 PUK** (the default): only 12 characters of the kind that Miftah21 makes. Small letters become capitals, typed hyphens and
  spaces are ignored, and the hyphens on the screen are never sent. Anything else stops with a message, and nothing is sent.
- **From another app:** 4 to 16 characters, sent exactly as typed, also hyphens, spaces and small letters.

The PUK is visible while you type, because it is copied from paper. You can hide it. After a wrong PUK, Miftah21 never tries the other
kind by itself.

The PUK is sent once, encrypted, and only to the card from the first tap. A wrong PUK uses one PUK try. Miftah21 shows
the tries left and asks before the last one. If the answer is lost, nothing is sent again: the next tap only reads.

## Card name

*Worked on a real card with applet 0.16.*

Any language. The card has room for 64 bytes: an English letter needs one, an Arabic letter two, and an emoji four or
more. **Anyone with the PIN can read the name, so write no secrets in it.** An empty name removes it.

- The card name and the vault name are the only fields with the phone's own keyboard. Miftah21 asks it not to learn from
  them, and autofill is off. What looks like a seed phrase or a private key is refused.

- It needs the PIN. The name is sent once, and only to the card from the first tap.
- It says "Name saved" only when the card gives back exactly the same name.

## Remove seed

*Worked on a real card.*

Deletes the seed from the card. The PIN, the PUK and the card name stay. **Without a backup of the seed,
the bitcoin is lost forever.**

- Miftah21 shows the fingerprint first and asks you to confirm that you have the backup.
- In one tap it checks that it is the same card, checks the PIN, checks the fingerprint, and only then
  sends the remove command, once.
- It says "Seed removed" only when the card itself reports that it has no seed. Special hardware between the phone and the card could
  fake this. Before you give the card away, check it again with another phone or reader.
- If the card moves away too early, the command is never sent again. Tap the card again, and Miftah21 reads
  whether the seed is still there.
- Cards with two-factor confirmation (2FA) turned on are not supported.

Applets up to 0.12-0.4, and some early 0.12-0.5 builds, get a new identity when a seed is removed. If such a
card moves away during the removal, Miftah21 cannot confirm that the next card is the same one, and says so.

## Factory reset

*Worked on real cards: the five taps with applet 0.12-0.5, and the one tap with 0.16.*

Erases the seed, the PIN, the PUK and the card name. No PIN is needed. **Without a backup of the seed, the
bitcoin is lost forever.** You confirm the backup, then type `RESET`.

| Applet | How |
|---|---|
| 0.16 and newer | One tap |
| 0.12-0.4 to 0.15 | Five taps. Take the card away completely between them. |
| Older | Not supported |

- **Keep all other cards away during the five taps.** Any other command would cancel the card's count, so
  Miftah21 cannot check which card it is. If the card has a fixed NFC number, Miftah21 notices a different card.
- The card counts the taps itself. If it answers with an unexpected number, Miftah21 stops.
- If an answer is lost, Miftah21 reads the card before anything else. It never repeats the command blindly.
- It says "Card reset" only when the card itself reports that it has no PIN and no seed. As above, check it with another phone or reader
  before you give it away.
- **Locked PIN on 0.15 and older:** the card may refuse to be set up again after a reset. Unlock it with the
  PUK first.
