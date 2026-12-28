<p align="center"><img src="art/icon.svg" width="112" alt=""></p>
<h1 align="center">Moondisc</h1>
<p align="center">Plays Blu-ray and Ultra HD Blu-ray ISO files on Android and Android TV, with the disc's own menus.</p>
<p align="center">English · <a href="README.zh-TW.md">繁體中文</a></p>

Most Android players skip a disc's menu and jump to the longest video. Moondisc starts the menu programs that are on the disc, both kinds (HDMV and BD-J), draws them with the GPU and lays them over hardware-decoded video.

> **Unencrypted discs only.** Moondisc has no way to decrypt anything, and it refuses discs that carry AACS. Please do not ask for it.

This is a beta. See [what has been tested](docs/STATUS.md).

## What it does

- Original menus: HDMV and BD-J, pop-up menus, animated menus and menu sounds
- Films in H.264, HEVC and VC-1; HDR on HDR screens, converted to normal range on others
- Dolby Digital, Dolby Digital Plus, TrueHD, DTS, DTS-HD and LPCM sound, decoded by the app itself
- Subtitles, chapters, resume, and skipping trailers with one key
- 3D discs: side by side, top and bottom, or red-cyan
- One app for phones and TVs, made to be used with a remote control
- English, 繁體中文, 简体中文, 日本語, 한국어, Español, Français, Deutsch

## Network drives use SMB

Moondisc opens discs from network drives over **SMB**, the protocol of Windows shared folders.

| | |
|---|---|
| Works with | SMB 2 and SMB 3: Windows file sharing, macOS, Linux (Samba), NAS systems, USB drives shared by a router |
| Does not work with | FTP, NFS, WebDAV, DLNA, SMB 1 |

If the router or NAS offers a choice of protocol, turn on **SMB 2 or newer**. The app only reads; it never changes anything on the drive. Passwords are stored encrypted with a key from the device's key store. How to set it up: [docs/NETWORK.md](docs/NETWORK.md).

## Install

Needs Android 7.0 or newer. Download the APK from the Releases page and open it. On a TV, send the file over with an app such as *Send files to TV*, or use `adb install`.

## Kodi

`kodi/context.moondisc` is an add-on for Kodi on Android that puts "Open in Moondisc" in the context menu of ISO files. Other apps can start a disc with a link: `moondisc://open?src=<address of the ISO, percent-encoded>`.

## Not supported

Encrypted discs, picture-in-picture, text subtitles (TextST), and BD-Live. Programs on a disc cannot reach the network.

## Build

Open the folder in Android Studio, or run `./gradlew assembleDebug`. The decoders are included ready-made in `app/src/main/jniLibs`; `native/build.sh` rebuilds them from their sources. [docs/CODE.md](docs/CODE.md) explains how the code is laid out.

## Help

Bug reports, translations and code are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). The translations were made by machine and need the eyes of native speakers.

## Licence

LGPL-2.1-or-later. Includes parts of libbluray, FFmpeg, edge264, dx and ASM; see [THIRD-PARTY.md](THIRD-PARTY.md). The Kodi add-on is GPL-2.0-or-later.

Moondisc is not connected with or endorsed by the Blu-ray Disc Association, Dolby, DTS or Kodi. Those names belong to their owners and are used only to say what the app works with.
