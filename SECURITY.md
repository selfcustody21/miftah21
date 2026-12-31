# Security

> Miftah21 is a beta version. There was no outside security audit. Use small amounts only, and keep your seed backup.

## Report a security problem

**Do not open a public issue.** Write to: **contact@selfcustody21.com**

Say what you found, with which app and card version, and how to repeat it. Use a test card without bitcoin. Never send a real PIN,
PUK, seed, passphrase or xpub. You get an answer as soon as possible. Please give us time to fix it before you publish it.

Only the newest version gets fixes.

## What Miftah21 protects against

- **A hacked wallet app.** Miftah21 calculates addresses, change and amounts itself. It shows every address that gets money, and
  signs only exactly what you saw.
- **A false address or vault.** The public key on your card must fit. For a vault this is not enough: a false vault can have a real key of
  your card too. So the result is green only for a saved vault, or after you compared all its public keys with your backup.
- **A fake card,** when its certificate does not match the card. Miftah21 checks it without internet. Such a card gets no seed. It
  cannot export a public key, show an address as yours, or sign. A new card is checked right after its setup.
- **Inputs of different vaults.** A payment that mixes them is refused. If you sign without your vault, Miftah21 can only compare what the wallet
  app says about the keys. That is no proof, so with two or more inputs it shows an orange note. Scan the vault to be sure.
- **Other apps.** No screenshots, no phone keyboard for secrets, no copying of secrets. How well Miftah21 can protect you from windows on
  top and from accessibility apps depends on your Android version, see below.
- **Lost connections.** A PIN, PUK, seed or erase command is never sent twice by itself.

## Your Android version matters

| | Protected | Not protected |
|---|---|---|
| **Windows of other apps on top** | **Android 12 and newer:** Android hides them while Miftah21 is open. **Android 8 to 11:** Miftah21 ignores your touches while something covers a part of the page, and says so | **Android 8 to 11:** the window itself can still be there and hide or change what you read. On the pages where you type a card name or a vault name, only touches on the covered place are ignored. **Every version:** windows of apps with accessibility access. Android does not hide or report them |
| **Apps with accessibility access** | Miftah21 hides PIN, PUK, passphrase, seed words and the public key that you export. **Android 8 to 13:** from all of them. **Android 14 and newer:** when an app that did not come with your phone has this access. With only the apps of your phone, Android gives the secrets just to those that say that they are a tool for people with disabilities. Android does not check if that is true | **Every version:** if you choose "Use a screen reader", all of them can read your secrets until you leave Miftah21. An app that can press buttons for you could also choose it. Addresses, amounts and the public keys of a vault are not hidden on any version |

**A warning about accessibility access.** On every Android version, Miftah21 shows an orange page with the names of the apps that have this
access, except those that came with the phone. After "I know these apps, continue", it comes again only for a new app. This is a warning
and not full protection: Miftah21 cannot take the access away, and a harmful app could even press "continue" for you. If you do not
know an app in the list, turn off its access before you use Miftah21.

Use the newest Android that you can. Allow accessibility access only for apps that you really need.

## What it cannot protect against

- **A hacked phone.** The card has no screen, so the phone shows you what you sign. Who controls the phone can show something else.
- **Your backup.** Who has your seed words has your bitcoin. If you lose both the card and the words, nobody can help.
- **Special hardware between the phone and the card.** It could fake a status, for example "Seed removed" or "Card reset". Before you give
  a card away, check it again with another phone or reader.
- **A card with bad software** could hide secret data in its signatures. Miftah21 cannot see this, because Satochip cards do not support
  a check for it (anti-klepto, also called anti-exfil). Use a genuine card, or install the official applet yourself. We want to support
  this check when the Satochip applet offers it.
- **A fake card without a certificate.** This is also normal for a DIY card, so Miftah21 cannot tell them apart. It asks you once
  before you import a seed, also when it could not check the card. Bought as an original Satochip? Contact Satochip.
- **Somebody near your card.** Any app that is a few centimeters away can read some facts from the card without the PIN, and can use up the PIN
  tries. See [What anybody can read from your card](docs/USER-GUIDE.md#what-anybody-can-read-from-your-card).
- **Memory.** Miftah21 wipes secrets after use, but Android can keep short-lived copies.
- **Amounts of some SegWit payments.** If the wallet app leaves out the earlier payments, Miftah21 cannot check the amounts, and
  the real fee could be much higher. It tells you, and you must confirm that you sign this payment only once.
- **The person you pay.** Miftah21 cannot know whose address it is. Compare it over another channel.

Details: [How Miftah21 works](docs/TECHNICAL.md).
