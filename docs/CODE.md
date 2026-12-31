# How the code is laid out

There are no library dependencies: everything the app needs is in this repository.

BD-J menus are Java programs written for a disc player. The first time a disc is opened, its JAR files are converted to DEX (`java.awt` and `java.rmi` are renamed on the way) and kept in the cache. They then run on a small AWT that only records drawing commands, which the GPU plays back over the video.

| Where (`app/src/main/java`) | What |
|---|---|
| `io/github/moondisc` | The player |
| · `Udf`, `Extract`, `Disk` | Reading the ISO, from a file or the network |
| · `BdFiles`, `DiscCore` | index, MovieObject, BDJO, MPLS and CLPI files; titles, timeline, marks, registers |
| · `Converter`, `Linker` | JAR to DEX; lists what a program asks for and does not find |
| · `Ifo`, `DvdCore`, `DvdVm` | DVD: the tables, the player, and the commands of menus |
| · `DvdClip`, `DvdOverlay` | DVD: recordings handed on as if they were Blu-ray clips; subtitles and buttons |
| · `VcdCore`, `VcdClip`, `Raw` | Video CD: the lists that make its menus, its tracks handed on in the same way, and CD images with whole sectors |
| · `Iso9660`, `Folder`, `Optical`, `UsbDrives` | Other sources: older disc images, folders, and drives on USB |
| · `Hdmv` | HDMV menus: navigation commands, button pages, animations |
| · `GpuBackend`, `CpuBackend`, `MenuRenderer` | Drawing the recorded commands; HDR to SDR |
| · `CodecPlayer`, `Decoder`, `SoftVideo`, `Painter` | Video: hardware decoders, and FFmpeg for VC-1 |
| · `Stereo`, `Eye` | 3D discs |
| · `Merge` | 3D discs for the device's own decoder: both eyes as one H.264 stream |
| · `Output` | Which way a box sends the picture to the TV |
| · `AudioReader`, `AudioPump`, `AudioDecoder`, `TrackOut` | Sound, and keeping the picture in step with it |
| · `Subs`, `SoundBank`, `SoundPlayer` | Subtitles and menu sounds |
| · `Smb`, `Net`, `Vault`, `SignIn` | Network drives, browsing, stored passwords, signing in on a TV |
| · `Ui`, `Pen` | The interface. It does not touch Android, so tests can draw it on a PC |
| · `L` | Texts, from `res/values*/strings.xml` |
| · `Link` | `moondisc://open?src=...` |
| `org/videolan`, `org/bluray`, `org/blurayx`, `org/havi`, `org/dvb`, `org/davic`, `javax/tv`, `javax/media`, `javax/microedition`, `com/aacsla` | BD-J classes, changed from libbluray |
| `bdjrt` | The replacement for AWT and RMI |
| `com/android/dx`, `org/objectweb/asm` | JAR to DEX tools |

`native/` holds the C code between Java and the decoders. `tests/run.sh` checks the interface, every language and the link parser on a PC. It also reads thousands of damaged discs, made by `BrokenTest`: each has a kind and a number, and the same two always give the same damage, so a failure can be repeated (see the top of that file). The decoders in C are not part of this.

## Limits on purpose

- No decryption. Discs with an `AACS` folder are refused, and so are DVDs with scrambled sectors. A USB drive is only sent plain reading commands; what it refuses to read stays unread. The classes in `com/aacsla` are empty shells from libbluray: some menus on unencrypted discs look for their names. They hold no keys, and every request for AACS data gets nothing.
- Programs from a disc get no network. Ordinary sockets are switched off for the whole app; only the SMB client, which uses channels, can connect.

When `Converter.java` or `Fence.java` changes, raise `Converter.VERSION` and run `tests/converter.sh --write`; the tests fail otherwise. Converted programs are kept over updates of the app, so without this the old rules would stay in use.
