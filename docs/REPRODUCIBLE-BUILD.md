# Check the app file

You do not have to trust the ready-made app file (APK). You can build Miftah21 yourself from this source code, and compare. This page
says how. It is for people who know a command window.

**You only want to know if your download is complete and from SelfCustody21?** Then [the check for testers](TESTING.md#2-check-the-download) is enough.

## Result

| Version | Built on | Result |
|---|---|---|
| 0.1.0-beta.2 | a Mac (Apple chip), in a new folder and with empty caches | The same. Only the signature is different, see [below](#what-is-different-and-why) |
| 0.1.0-beta.1 | a Mac (Apple chip), in a new folder and with empty caches | The same. Only the signature is different, see [below](#what-is-different-and-why) |

It was not tried on Linux or Windows yet. The person who tried it is from SelfCustody21. If you try it, [tell us](TESTING.md#5-report) the
result, also when it is the same.

## 1. What you need

| Tool | Version |
|---|---|
| Java (JDK) | 17. The test used OpenJDK 17.0.21.1 |
| Android SDK Platform | `platforms;android-37.0`, revision 2 |
| Android SDK Build-Tools | `build-tools;36.0.0` |
| Android NDK | not needed. The test did not use one |
| Python | 3, only to compare |
| Git | any |

You do not need to install Gradle, Kotlin or the libraries. The build downloads the right versions by itself, and stops if a checksum is
wrong. For this it needs the internet. The app itself never does.

`JAVA_HOME` must point to the JDK, and `ANDROID_HOME` to the Android SDK.

## 2. Build it

Take the version that you want to check. This example is for 0.1.0-beta.2:

```
git clone https://github.com/selfcustody21/miftah21.git
cd miftah21
git checkout v0.1.0-beta.2
./gradlew --no-build-cache :app:assembleRelease
```

On Windows, write `gradlew.bat` instead of `./gradlew`.

**Only for 0.1.0-beta.1** you need one more option after `--no-build-cache`: `--dependency-verification lenient`. In that version, the checksums of a few small description files are
missing, and with empty caches the build would stop. No checksum of the app's own libraries is missing. With this option a wrong checksum is
only a warning, so read what the build says. From 0.1.0-beta.2 on, leave it out.

Your app file is `app/build/outputs/apk/release/app-release-unsigned.apk`. It has no signature, so a phone does not install it.

## 3. Compare it

Put the downloaded APK into the folder `miftah21`. Then:

```
python3 docs/compare-apk.py app/build/outputs/apk/release/app-release-unsigned.apk Miftah21-v0.1.0-beta.2.apk
```

The small program [compare-apk.py](compare-apk.py) is in the folder `docs`. It only reads the two files, and it is short enough to read it
yourself. It is not in the source code of 0.1.0-beta.1. For that version, copy it from the newest version first.

You see `THE SAME`, or a list of the files that are different. If something is different, check the versions of your tools first. If it stays,
[tell us](TESTING.md#5-report).

Do not only unpack both files and compare the folders. Some names inside an APK differ only in capital and small letters. Windows and Mac put
such files on top of each other, and then you could miss a difference.

## 4. Which source code is inside?

Each APK says from which commit it was built:

```
unzip -p Miftah21-v0.1.0-beta.2.apk META-INF/version-control-info.textproto
```

The number after `revision` must be the same as:

```
git rev-parse "v0.1.0-beta.2^{commit}"
```

For 0.1.0-beta.2 it is `f49033f52be11e37667abe88cd12beca622da56b`.

This number alone is no proof, because anyone could write it into an APK. The proof is step 3.

## What is different, and why

The downloaded APK has a signature, and yours has none. Nobody but SelfCustody21 can make this signature. Android needs it to install the app.

The signature is not a file inside the APK. It is a block between the files and the list of the files, with some empty bytes (zeros) before it.
The compare program leaves out exactly this, and compares all other bytes.
