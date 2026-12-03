# SHAI Loader — ETHNIR panel integration

Android app built with Kotlin and the Android SDK.

## Build

JDK 17 and Android SDK 35 are required. Run `./gradlew assembleDebug`.

## Panel protocol

This branch targets `https://ethnir.x10.mx`. Authentication uses protocol v2, build 1, a random nonce and a signed device-bound lease. The pinned public RSA key matches the panel archive; no private key is included.

VPN connections are allowed. The splash screen and license redemption no longer reject tunnel interfaces such as TUN, WireGuard or PPP. HTTPS certificate validation and RSA verification remain mandatory; a VPN that breaks connectivity or TLS can still prevent authentication.

The loader reads the dynamic categories in `/online-release.php?action=catalog`, verifies each published release through `action=manifest`, and polls `action=revision` every 15 seconds while signed in. Tap the library count to refresh manually. Unpublished and inactive categories cannot be downloaded.

Downloads are verified against the signed release ID, status, size and SHA-256, then saved under the app-private `files/verified-releases` directory.

The downloaded release enables a **Launch game** action. This action checks the current signed manifest, validates the license again, checks the cached file against the signed size and SHA-256, and requests Android to open CODM Garena (`com.garena.game.codm`). After a successful launch request, the button becomes **Launch again**. These actions **do not inject** the library. ETHNIR releases lack the legacy runtime injection `KEY` field; the existing native command builder and assets are unchanged and remain disconnected. No per-category free/premium mapping is defined in the recovered backend; the server should enforce release authorization if categories require separate entitlements.

Live panel access, Android compilation and device testing are not verified in this environment.
