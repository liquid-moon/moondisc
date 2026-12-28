<p align="center"><img src="art/icon.svg" width="112" alt=""></p>
<h1 align="center">Moondisc</h1>
<p align="center">Plays Blu-ray, Ultra HD Blu-ray and DVD on Android and Android TV, with the disc's own menus.</p>
<p align="center">English · <a href="README.zh-TW.md">繁體中文</a></p>

Most Android players skip a disc's menu and jump to the longest video. Moondisc runs the menus that are on the disc: HDMV and BD-J on Blu-ray, and the menus of DVD-Video.

> **Unencrypted discs only.** Moondisc has no way to decrypt anything, and it refuses discs that carry AACS (Blu-ray) or CSS (DVD). Most discs from a shop do. Please do not ask for it.

This is a beta. See [what has been tested](docs/STATUS.md).

## What it does

- Original menus: HDMV, BD-J and DVD, pop-up menus, animated menus and menu sounds
- From ISO files, from folders with `BDMV` or `VIDEO_TS`, and from a disc drive on USB
- Films in H.264, HEVC, VC-1 and MPEG-2, with interlaced DVD pictures put together; HDR on HDR screens, converted to normal range on others
- Dolby Digital, Dolby Digital Plus, TrueHD, DTS, DTS-HD, MPEG and LPCM sound, decoded by the app itself
- Subtitles, chapters and resume
- Settings for the languages of sound, subtitles and disc menus, buffering, HDR, 3D, sound output and sound delay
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

## Disc drives on USB

Connect the drive before or after starting the app, choose **USB disc drive** and allow access when Android asks. Neither root nor a changed drive firmware is needed: the app sends the drive ordinary reading commands.

- The device must support USB host (OTG). Many phones and TVs give too little power for a drive; use a powered hub or a drive with its own supply.
- Discs from a shop are usually encrypted and will not play. Home-made and other unprotected discs do.

## Install

Needs Android 7.0 or newer. Download the APK from the Releases page and open it. On a TV, send the file over with an app such as *Send files to TV*, or use `adb install`.

## Kodi

`kodi/context.moondisc` is an add-on for Kodi on Android that puts "Open in Moondisc" in the context menu of ISO files. Other apps can start a disc with a link: `moondisc://open?src=<address of the ISO, percent-encoded>`.

## Good to know

- **4K discs need a device with a 4K decoder.** Many 1080p projectors and small boxes have none; the app then says so.
- **3D is decoded by the processor** and needs a fast one. When the device is too slow, the app changes to 2D.
- **Sound leaves the device as PCM**: stereo, or 5.1 and 7.1 when an HDMI output takes it. Dolby Atmos and DTS:X play as their 5.1 or 7.1 base, and Dolby Vision as HDR10.
- The first time, a disc with a Java menu takes up to a minute or two on slow devices, because its menu program is converted.

## Not supported

Encrypted discs, HD DVD, Video CD, picture-in-picture, text subtitles (TextST), and BD-Live. Programs on a disc cannot reach the network.

## Build

Open the folder in Android Studio, or run `./gradlew assembleDebug`. The decoders are included ready-made in `app/src/main/jniLibs`; `native/build.sh` rebuilds them from their sources. [docs/CODE.md](docs/CODE.md) explains how the code is laid out.

## Help

Bug reports, translations and code are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). The translations were made by machine and need the eyes of native speakers.

## Licence

LGPL-2.1-or-later. Includes parts of libbluray, FFmpeg, edge264, dx and ASM; see [THIRD-PARTY.md](THIRD-PARTY.md). The Kodi add-on is GPL-2.0-or-later.

Moondisc is not connected with or endorsed by the Blu-ray Disc Association, Dolby, DTS or Kodi. Those names belong to their owners and are used only to say what the app works with.
