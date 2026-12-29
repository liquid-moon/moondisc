# What has been tested

As of version 0.14. Everything was tested with unencrypted disc images; "PC" means automatic tests without a device.

| | Result |
|---|---|
| BenQ GV50 projector (Google TV, Android 14, 1080p, 32 bit) | HDMV and BD-J menus over SMB. An H.264 disc ran for 11 minutes without a late picture; VC-1 films and an HDMV menu likewise for shorter times. 4K: the chip has no decoder for it, and the app says so. 3D: too slow, the app changes to 2D. With 0.13.26 to 0.13.28: a USB DVD drive (Hitachi-LG) with an unencrypted NTSC disc, VC-1 with its own decoder, 480i MPEG-2 on Blu-ray with its own decoder and, for 4:3, with the built-in one: none late. Mirroring in Android Studio slows it down to 10 pictures a second, so measure without. |
| Samsung Galaxy S24 Ultra (Android 17) | Checked with 0.13.17 to 0.13.25, from a network drive: a 4K HDR disc, BD-J and HDMV discs in 1080p, films and a bonus disc in VC-1 (with the built-in decoder, as the one of the phone leaves blocks in fades), a 3D disc side by side, an HDMV disc with 29.97 fps. Menus, going in and out, resuming, HDR, settings, closing. DVD not checked. |
| Android TV emulator | HDMV and BD-J menus, pop-up menus, VC-1, 3D output, opening from a link; with a version before 0.9 |
| Menus of 90 disc images | PC only, 0.13.16: started, main menu reached, buttons moved and pressed, by an automatic test without pictures or sound. All started; one bonus disc plays straight through and has no main menu. |
| MPEG-2 on Blu-ray with the built-in decoder | PC only, 0.13.26: clips of 11 discs, 480i, 1080i and 1080p, decoded with the right number of pictures and in order. 480i seen on the GV50; 1080 not yet seen on a device without a decoder of its own. |
| Bad networks | Cuts, long silence, very slow and very late answers: PC only |
| Hostile discs and network drives | PC only, see SECURITY.md |
| DVD | A home-made one on the PC, an unencrypted NTSC disc in a USB drive on the GV50. Its menu with a remote control: not yet |
| Sound | Decoders checked on a PC. Surround sound over HDMI has not been tried. |
| A whole film from beginning to end on a TV | Not yet |
| 4K on a TV or box | Not yet |
| USB disc drives | One DVD drive on the GV50. Blu-ray drives: not yet |
| Camera discs (AVCHD) | Not yet |
| 3D glasses and headsets | Not yet; only the pictures were checked |
| Kodi add-on | Installs, shows its menu entry and builds the right link on Kodi 20 for Linux. Not tried on Kodi for Android. |

Reports from real devices help the most. Please say which device, which kind of menu, and attach the log (Settings, Share log).
