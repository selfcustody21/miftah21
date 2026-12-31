# Third-party source

Miftah21 itself is under `GPL-3.0-only`. The work of other people listed here keeps its own license, copyright lines and notices.

## satochip-lib 0.3.8

An unchanged copy of the `satochip-lib` folder from
https://github.com/Toporin/Satochip-Java

| | |
|---|---|
| Tag | `0.3.8` |
| Commit | `02dfd49fee31396ea1ae074fba951a958bc97272` |
| Git tree of `satochip-lib` | `0fd8eb72cf9b77afea2f396634850ba93fc5684e` |
| License | Apache 2.0, see `licenses/satochip-lib/LICENSE` |

It is based on [status-keycard-java](https://github.com/status-im/status-keycard-java), also Apache 2.0.

The upstream `satochip-android` module is not used, because it adds internet, Bluetooth and
location permissions.

Do not edit these files. A git tree hash covers every file name and every byte, so this command
proves that the copy matches upstream:

```
git rev-parse HEAD:third_party/satochip-lib
```

It must print the tree hash above. To get the same hash from upstream, run this in a clone of
Satochip-Java:

```
git rev-parse 0.3.8:satochip-lib
```

## Hummingbird 1.8.0

An unchanged copy of the `src` folder from https://github.com/sparrowwallet/hummingbird. It puts the parts of an
animated QR code (Uniform Resources, `ur:...`) together again.

| | |
|---|---|
| Version | `1.8.0`. Upstream has no git tag for it. The commit is called "bump to v1.8.0" |
| Commit | `77025ee47795aa10c811c8b6a7aebddacebb4bd6` |
| Git tree of `src` | `e7b8c15812151a51ecc02dc526c4b24d486ad27f` |
| License | Apache 2.0, see `licenses/hummingbird/LICENSE`. It is based on URKit by Blockchain Commons, see `licenses/hummingbird/LICENSE (URKit)`. Two files say so themselves: `BC32.java` is Copyright 2018 Coinomi Ltd, Apache 2.0, and `RandomXoshiro256StarStar.java` is in the public domain |

Its main code is also the same, byte for byte, as the source published for 1.8.0 on
[Maven Central](https://repo1.maven.org/maven2/com/sparrowwallet/hummingbird/1.8.0/).

`build.gradle.kts` is Miftah21's own: the upstream build file needs plugins for publishing. Do not edit anything in
`src`. This proves that the copy matches upstream, and must print the tree hash above:

```
git rev-parse HEAD:third_party/hummingbird/src
```

In a clone of Hummingbird, this gives the same hash:

```
git rev-parse 77025ee:src
```

What a review of this code and of the CBOR library below found:

- No network, no files, no logging. Three methods that print to the console are never used.
- Damaged data is refused: nesting is limited to 64 levels, and no length can be larger than the data itself.
- An animated code may have up to 65,536 parts, and there is no limit for all of them together. That is too much for a
  phone, so Miftah21 has its own, much smaller limits, see `AnimatedVault`.

## CBOR 0.9

`co.nstant.in:cbor:0.9` reads the data inside a `ur:...` code. Hummingbird needs it. It is plain Java, downloaded from
[Maven Central](https://repo1.maven.org/maven2/co/nstant/in/cbor/0.9/), not copied here.

| | |
|---|---|
| SHA-256 of `cbor-0.9.jar` | `5ef465c47e34c6b13f93ece2ff49e94b933d69cf9f172cc4997418303884da73` |
| Source | The published source is the same as commit `7bd126358541cc4bb0151b9ad83a2d5b34eace6a` of https://github.com/c-rack/cbor-java. Upstream has no git tag for 0.9 |
| License | Apache 2.0, see `licenses/cbor/LICENSE` |

The checksum is pinned in `gradle/verification-metadata.xml`. The ready-made file was also compared with a new build of
its source: the same 63 classes with the same calls. Only the style of the compiler is different.

## Bouncy Castle 1.87

`org.bouncycastle:bcprov-jdk15to18:1.87` is needed by satochip-lib. It is downloaded from
[Maven Central](https://repo1.maven.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.87/), not copied here.

| | |
|---|---|
| SHA-256 of `bcprov-jdk15to18-1.87.jar` | `0f1ae1e90adbdf1804f53c5bd3b5e43085ae367c0bd82f1035911a810d9e796d` |
| License | Bouncy Castle License (MIT), see `licenses/bouncycastle/LICENSE` |

satochip-lib itself asks for version 1.86. Its files stay unchanged, so the newer version is set in the main `build.gradle.kts`.
The checksum is the same as in the official list of Bouncy Castle, and it is pinned in `gradle/verification-metadata.xml`.

## ZXing core 3.5.4

`com.google.zxing:core:3.5.4` draws the QR codes and reads the seed QR codes. It is plain Java, works offline and needs no
permission. It is downloaded from [Maven Central](https://repo1.maven.org/maven2/com/google/zxing/core/3.5.4/),
not copied here.

| | |
|---|---|
| SHA-256 of `core-3.5.4.jar` | `71de5d89341b5fcf5dd89da7f44e84d825d0e084cdf3ec77c9abe26b0f0ceb13` |
| License | Apache 2.0, see `licenses/zxing/LICENSE` |

The checksum is pinned in `gradle/verification-metadata.xml`. A file with any other checksum stops the
build.

## SeedQR examples

`app/src/test/resources/seedqr/vectors.txt` has the nine published example seeds from the SeedQR description of
https://github.com/SeedSigner/seedsigner (MIT License, Copyright (c) 2021 SeedSigner). They are only used by tests
and must never be used for real money.

## BIP39 English word list and test vectors

`app/src/main/resources/bip39/english.txt` is an unchanged copy of `bip-0039/english.txt` from
https://github.com/bitcoin/bips. A test checks its SHA-256:

```
2f5eed53a4727b4bf8880d8f3f199efc90e58503646d9ff8eff3a2ed3b24dbda
```

BIP39 says that it "falls under the MIT License". The same file, byte for byte, is also in
https://github.com/trezor/python-mnemonic (MIT License, Copyright (c) 2013-2016 Pavol Rusnak), see `licenses/bip39/LICENSE`.

`app/src/test/resources/bip39/vectors.txt` holds the words and seeds of the official vectors with 12 and 24
words, from `vectors.json` in https://github.com/trezor/python-mnemonic (MIT License). It is used only by the tests.

## PSBT examples

`app/src/test/resources/psbt/bip174.txt` holds the official valid and invalid examples of BIP174 from
https://github.com/bitcoin/bips (BSD-2-Clause), and `bip174-signed.txt` its signed ones. `sparrow.txt` holds unsigned
payments that the library of Sparrow Wallet (drongo) made from published test seeds. They are used only by the tests.

## Other test data

Used only by the tests:

| File or data | Source and license |
|---|---|
| `address/segwit.txt` | BIP173 and BIP350, BSD-2-Clause |
| `address/bip129.txt`, `address/bip383.txt` | BIP129 and BIP383, BSD-2-Clause |
| `address/bip67.txt` | BIP67, public domain |
| `address/crypto-output.txt` | BCR-2020-010 by Blockchain Commons, BSD-2-Clause Plus Patent |
| `bbqr/real-scan.txt` | https://github.com/coinkite/BBQr, public domain (Unlicense) |

JUnit 4.13.2 (Eclipse Public License 1.0) and Hamcrest 1.3 (BSD) run the tests on a computer. They are downloaded from Maven Central.
They are not in this repository and not in the app.
