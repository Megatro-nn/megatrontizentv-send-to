# Megatron Send

Phone apps for [Megatron](https://github.com/Megatro-nn/megatron-tizen-tv) ([website](https://megatro-nn.github.io/megatron-tizen-tv/)), the media player for Samsung Tizen TVs. Share a stream link from your phone and play it on the TV with one button.

- **Android** app (APK) in `android/`
- **iOS** app (IPA for sideloading) in `ios/`
- Or no app at all: the [send page](https://megatro-nn.github.io/megatron-tizen-tv/send/)

## How it works

Same pairing code and mailbox as the TV app. On the TV open **Settings, Cast from another device**: it shows a QR code and a code. Scan it once in the app. After that, share a link to the app (or paste it) and tap **Send to TV**. On the TV press **Get URL from device**.

Links travel through the free [ntfy.sh](https://ntfy.sh) service. No account. **Keep your pairing code private:** anyone who has it can send links to your TV. You can make a new code in the TV app's Settings.

Features: share-sheet entry, QR pairing, recently sent list, a queue (the TV picks up one link at a time, the newest), light and dark look.

## Install

**Android:** download [megatron-send.apk](https://github.com/Megatro-nn/megatrontizentv-send-to/releases/latest/download/megatron-send.apk) and open it. Allow "install unknown apps" when asked. Needs Android 7 or newer.

**iOS (iOS 14 and newer):** the IPA is unsigned. Install it with a sideloading tool such as TrollStore, AltStore or Sideloadly. Apple does not allow normal installs outside the App Store without signing. Download [megatron-send.ipa](https://github.com/Megatro-nn/megatrontizentv-send-to/releases/latest/download/megatron-send.ipa). You can also build it yourself with the workflow in the **Actions** tab.

## Building

- Android: `cd android && gradle assembleDebug` (JDK 17, Android SDK 34).
- iOS: the workflow `.github/workflows/build-ipa.yml` builds the IPA on a free GitHub macOS runner using [XcodeGen](https://github.com/yonaskolb/XcodeGen).

## Credits and license

Megatron is a fork of [Tessel](https://github.com/PatrickSt1991/tessel-tizen-tv) by Patrick (@PatrickSt1991), MIT license. Megatron Send is MIT licensed, made by Megatro-nn. Not affiliated with Samsung or Apple.

Support: [ko-fi.com/megatronazx](https://ko-fi.com/megatronazx)
