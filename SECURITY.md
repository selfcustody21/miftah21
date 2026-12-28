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
- **A false address or vault.** The public key on your card must fit.
- **A fake card,** when the genuine one has a certificate. Miftah21 checks it without internet.
- **Other apps.** No screenshots, no windows on top, no phone keyboard for secrets, no copying of secrets.
- **Lost connections.** A PIN, PUK, seed or erase command is never sent twice by itself.

## What it cannot protect against

- **A hacked phone.** The card has no screen, so the phone shows you what you sign. Who controls the phone can show something else.
- **Your backup.** Who has your seed words has your bitcoin. If you lose both the card and the words, nobody can help.
- **A card that lies about its random numbers.** A manipulated card could leak its key through its signatures. No app can see that
  in one signature. Buy cards only from a source you trust.
- **A fake card without a certificate.** Cards that you make yourself have none either, so Miftah21 cannot tell them apart.
- **Memory.** Miftah21 wipes secrets after use, but Android can keep short-lived copies.
- **Amounts of some SegWit payments.** If the wallet app leaves out the earlier payments, Miftah21 says that it cannot check the
  amounts.
- **The person you pay.** Miftah21 cannot know whose address it is. Compare it over another channel.

Details: [How Miftah21 works](docs/TECHNICAL.md).
