# SHAI Loader — ETHNIR panel integration

Android app built with Kotlin and the Android SDK.

## Build

JDK 17 and Android SDK 35 are required. Run `./gradlew assembleDebug`.

## Panel protocol

This branch targets `https://ethnir.x10.mx`. Authentication uses protocol v2, build 1, a random nonce and a signed device-bound lease. The pinned public RSA key matches the panel archive; no private key is included.

The loader reads the dynamic categories in `/online-release.php?action=catalog`, verifies each published release through `action=manifest`, and polls `action=revision` every 15 seconds while signed in. Tap the library count to refresh manually. Unpublished and inactive categories cannot be downloaded.

Downloads are verified against the signed release ID, status, size and SHA-256, then saved under the app-private `files/verified-releases` directory.

The ETHNIR release schema does not contain the legacy runtime package or JNI entry metadata. This branch does not attempt runtime execution; it is a verified panel client and release downloader. The existing native command builder and native assets are unchanged. No per-category free/premium mapping is defined in the recovered backend; the server should enforce release authorization if categories need separate entitlements.

Live panel access, Android compilation and device testing are not verified in this environment.
