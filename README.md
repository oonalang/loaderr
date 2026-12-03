# SHAI Loader — SHAI catalog runtime branch

Android/Kotlin loader with the original SHAI catalog and native-loader command path.

## Build

JDK 17 and Android SDK 35 are required. Run `./gradlew testDebugUnitTest assembleDebug`, or use the **SHAI Loader Android build** GitHub Action on `shaii-injection-fix`.

## Server and runtime behavior

This branch uses `https://shaii.x10.mx/loader/catalog` (with `/Loader/index.php` as the original fallback) and `https://shaii.x10.mx/connect`. The catalog is Base64-encoded JSON containing `DATA` entries with `NAME`, `TYPE`, `GAME`, `ARCH`, `KEY`, and `DOWNLOAD`. The runtime `KEY`, game package, architecture and library download come from the **same SHAI catalog entry**. This branch does **not** combine ETHNIR releases with SHAI loader keys.

The flow is Redeem → Choose library → Download ELF → Prepare native assets → Inject. After the native loader exits successfully, the action changes to Reinject; a zero exit code alone does not prove the game loaded the library.

The loader uses the existing original native assets. This branch validates missing catalog fields, guards against incomplete files, performs potentially slow file operations off the UI thread, and reports exit codes and categorized errors. Auto mode requests a game launch first; manual mode only runs the selected native command. VPN interfaces are not blocked; HTTPS remains required.

## Constraints

The live SHAI endpoint could not be queried in the development environment. A catalog entry without a real `KEY` cannot be used. Injection depends on OS process permissions and the target application's runtime environment. Neither success on a real device nor CSpace compatibility is established by APK compilation.

The bundled ARM/ARM64 native-loader binaries are unchanged. Keep any release signing keys outside public Git repositories.
