# Contributing

Thank you for helping. The easiest way is to [test](docs/TESTING.md) and to open an issue.

**Never post a PIN, PUK, seed, passphrase, xpub, full address, or photos that show them.** Security problems go to the contact in
[SECURITY.md](SECURITY.md), not into an issue.

## Rules for code

- Open an issue first, before a large change.
- One change in each pull request, with tests.
- No new permission. The build stops if one is added.
- No new library without a talk first. Versions and checksums are pinned.
- Do not change anything in `third_party/satochip-lib` or `third_party/hummingbird/src`.
- Do not copy code from other apps, also not from the Satochip applet or wallet apps. If you think that a part is needed, ask first:
  its license must fit GPL-3.0-only, and its notices must stay.
- Use only published test seeds and keys. Never real ones.
- No secrets, keys or card data in logs, and nothing new that is stored.
- Say honestly what you tested on a real card.
- Texts: short, simple, and the same word for the same thing.

By sending a pull request you agree that your work is under the GNU General Public License, version 3 (`GPL-3.0-only`),
like the rest of Miftah21.

## Build

You need JDK 17 and the Android SDK.

```
./gradlew :app:assembleDebug        # a debug app
./gradlew :app:testDebugUnitTest    # all tests on the computer
./gradlew :app:lintDebug
./gradlew :app:assembleRelease      # a release without a signature
```

SelfCustody21 signs a release later, on another computer. The key is never in this repository, and Gradle never sees it.
How everything works is in [docs/TECHNICAL.md](docs/TECHNICAL.md).
