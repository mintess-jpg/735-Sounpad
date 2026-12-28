[English](README.md) · [Azərbaycanca](README.az.md) · [Русский](README.ru.md) · [Changelog](CHANGELOG.md)

<img src="app/src/main/res/drawable-nodpi/logo.png" width="108" alt="735 Sounpad">

# 735 Sounpad

Android soundboard for the car and an optional Android companion for the phone.

## Installation

- Car · [735 Sounpad 2.1 APK](https://github.com/mintess-jpg/735-Sounpad/releases/download/v2.1/735-Sounpad-2.1.apk)
- Phone · [735 Share 1.3 APK](https://github.com/mintess-jpg/735-Sounpad/releases/download/v2.1/735-Share-1.3.apk)

Android 7 or later. Install only Sounpad on the head unit. Share is optional. These test APKs use the same signing keys as the previous local builds. An update requires the same package and signer. If you re-signed the installed APK in 735 Connect, use that same key again.

## Send without Share

While parked, connect both devices to the same trusted Wi-Fi. In Sounpad open **Phone → Web Remote**, scan the browser QR code or enter the address and PIN. Upload audio or an MP4/MOV with AAC audio. Web Remote uses local HTTP. Switch it off when done.

## Pair once with 735 Share

Enable **Phone → 735 Share** and generate a code. On the phone open Share, tap **Scan QR code**, allow camera access and scan the Share code. Check the details and tap **Pair with car**. Alternatively tap **Enter manually** and enter the IP address, 12-character ID and six-digit code. The code expires after three minutes. Pairing replaces the previous phone. Revoke access in Phone.

Keep Sounpad open and receiving on the same network. Choose a file in Gallery → Share → 735 Share. The phone decodes supported mono or stereo media to WAV and sends it over TLS. Files are saved without playing. Links are unsupported. Each input and WAV is limited to 250 MiB. If the address changes, discovery uses mDNS. Client isolation can prevent connections.

## Controls

Tap a pad to play or stop. Use the star for favorites. In Edit, tap to rename, recolor, change the icon or trim a copy. Hold and drag to reorder. Packs installs six signals in two groups.

Mixer includes Smart Boost, Sound Check, hold to play, looping, output, four themes and a floating remote for up to three pads with favorites first. The overlay needs permission. Start at low volume. ALARM is the startup audio mode. External speaker routing depends on the vehicle. Keep the factory pedestrian warning system active.

Both apps follow the system language initially. English is the fallback. Change EN/AZ/RU in Mixer or the Share home screen.

## In-app updates

In Sounpad open **Mixer → Updates**. In Share use **Updates** on the home screen. Choose stable releases or include previews, then tap **Check now**. The apps check GitHub only on request. Downloading requires confirmation. Android asks separately before installation. Update the car while parked.

The apps check the signed release index, APK hash, package, version code and signer. If your installed copy was re-signed, use the original installation method with the same key.

## Build

Use JDK 17, Android SDK 34 and Gradle 8.7. Run the following command from the repository root.

    gradle assembleDebug

- app/build/outputs/apk/debug/app-debug.apk
- share/build/outputs/apk/debug/share-debug.apk

CI builds may use a different debug key. Increase each changed app’s versionCode before publishing.

Publish both signed APKs and updates.txt in the same GitHub release. Set APK_KEYSTORE, APK_ALIAS, APK_STORE_PASSWORD and APK_KEY_PASSWORD locally for the original signing key. The example uses the current version codes.

    java tools/ReleaseIndex.java v2.1 10 2.1 5 1.3 dist
