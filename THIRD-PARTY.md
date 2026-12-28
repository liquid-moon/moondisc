# Parts by others

| Part | Where | Licence | Source |
|---|---|---|---|
| libbluray 1.4.1, Java part (changed) | `org/videolan`, `org/bluray`, `org/blurayx`, `org/havi`, `org/dvb`, `org/davic`, `javax/tv`, `javax/media`, `javax/microedition`, `com/aacsla` | LGPL-2.1-or-later | https://code.videolan.org/videolan/libbluray |
| FFmpeg 7.1.6 (with `native/ffmpeg-fixes.patch`), sound, VC-1 and MPEG-2 decoders | `libmoonaudio.so`, `libmoonvideo.so` | LGPL-2.1-or-later, no GPL parts switched on | https://github.com/FFmpeg/FFmpeg commit bfc1195a2bc9b3d88cd4d1fddfb23193a6ef08ee |
| edge264 (with `native/edge264-wait.patch`), 3D decoder | `libmoonstereo.so` | BSD-3-Clause | https://github.com/tvlabs/edge264 commit 9a9c72eabdd942f5a58df7f5230c3e4b89f21644 |
| dx | `com/android/dx` | Apache-2.0 | Android Open Source Project, taken from J2ME-Loader |
| ASM | `org/objectweb/asm` | BSD-3-Clause | https://asm.ow2.io, taken from libbluray |

The full texts are in `licenses/`. `native/build.sh` downloads exactly these versions of FFmpeg and edge264 and builds the libraries, so anyone can replace them with a changed version.

Changes to libbluray: native methods became the interface `Libbluray.Host`; `java.awt` and `java.rmi` became `bdjrt`; the parts that rewrite classes at run time, the security manager and the network parts were removed. The way HDMV menus run (`Hdmv.java`) follows libbluray's C code.
