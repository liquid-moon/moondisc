# Changes

## 0.16.0

- Video CDs play from BIN images, on the device or on a network drive, with the menus of version 2.0: number keys, arrow keys and touch. Where the disc says where its choices are on the screen, the chosen one gets a frame; otherwise its number is shown. Entry points are chapters, and the disc goes on where it was left. Tested on two phones and in the TV emulator
- Video CDs with one language on each side of the stereo sound: the audio menu offers the left or the right channel alone, heard from both speakers
- "Close this disc?": the answers stay where they are when the disc goes on by itself meanwhile. Before, one more answer could appear in between, and OK took that one
- Network drives: many routers allow only a few connections at once, five on some, for all devices together. The player kept the one it had listed folders with while a disc played; now it lets go of it, waits a moment when all places are taken, and says so when they stay taken
- Java menus of 3D discs come at once and stay as long as they should. They ask the player for a way to show 3D and waited five seconds, each time, for an answer that never came
- 3D discs play through the device's own decoder where possible: both eyes are turned into one ordinary H.264 stream, without a change to the pictures. When a disc or a device does not allow it, the CPU decodes as before
- 3D on slower TVs: pictures that come too late are left out before the work with them, so that the player can catch up. Reading from network drives makes far less rubbish in memory on systems that need the older way of connecting
- Damaged and made-up discs: tables that claim to be far larger than they are no longer use up the memory, and a damaged file system is reported as such. Found with a new test that reads thousands of damaged discs
- Blu-ray menus: a page that presses one of its buttons by itself as soon as it is shown now does so. Before, such a page stayed empty until OK was pressed. Found with a self-made test disc
- Java menus: a menu that shows itself and then waits to be drawn is drawn; before, the screen stayed empty until the disc asked again or a key was pressed. A disc that waits to be told its background picture has been read is told. Found with self-made test discs
- Java menus, found with more self-made test discs: a disc that asks to be told when the film reaches a certain time is told; a stop time set by the disc stops the film there; sounds from the disc's sound file play when a Java menu asks for them; the player's menu language and country are there for discs that read them as user preferences; a menu that listens for keys and for a pointer with the same object no longer gets every key twice
- New setting for boxes on a 4K TV, off by default: discs below 4K go out in 1080p, so that the TV enlarges them itself. Boxes otherwise send 4K all the time and do that before the TV can. The screen switches once when a disc is opened and back when it is closed. Tested on a PC only
- The log says whether a device has a decoder for Dolby Vision, and for which profiles
- Made for Android 16 (target API 36): Back works there as before, the picture stays beside the camera hole, and tablets keep the player in landscape. Nothing changes on Android 14 and older

## 0.15.0

Older TVs
- Android 7: discs with Java menus start and network drives connect; with 0.14.0 neither may have worked there
- 4K on slower processors: discs are read in larger pieces and taken apart faster. When a disc is a little too slow, the player stops once to collect instead of leaving pictures out
- Sound also starts when hardly anything has been read ahead

Opening discs
- "Open ISO or disc folder": phones can choose a folder with `BDMV` or `VIDEO_TS`, not only ISO files
- ISO files and folders on USB sticks and disks are listed
- Only disc drives are called one: sticks are left out, and a device that cannot be told apart is asked about first
- When a network drive cannot be reached, the system's reason is shown

Going on with a film
- DVDs and discs without Java: before the disc is opened, the app asks whether to go on or start over, and goes on with menus, sound and subtitles as they were. Settings can answer this for good
- Discs with a Java menu start from the beginning, unless the disc itself remembers the place

Remote control and touch
- During a film the arrow keys go to a Java disc first; OK brings up the player's buttons, holding OK opens the disc's pop-up menu
- Back offers the disc's main menu before closing
- Phones: menus are worked by swiping and tapping, a swipe is one step; swiping sideways over a film seeks
- The same buttons and entries in the same places on phones and TVs

Sound
- Passthrough: Dolby and DTS tracks can go to a receiver or sound bar undecoded
- Surround sound is handed to the system when it can make spatial audio from it
- 6.1 is played as surround sound, no longer mixed to stereo
- Music that menus keep in a file of its own is played

3D
- A phone on an HDMI cable: side by side and top and bottom fill the whole TV with nothing but the picture, and the phone keeps the buttons. The TV's own 3D mode has to be switched on by hand
- Screens that take both eyes whole (1920x2205 or 3840x1080) get them, if the phone offers that size
- Devices that are too slow for 3D are offered 2D first

Repairs
- DVDs whose film begins at a certain part no longer stop when it is started from the menu
- Menus that measure the player with thousands of pictures no longer end the app on small graphics chips
- Menus that test the speed of drawing keep their movements
- Discs whose programs wait for each other close in about 3 seconds, not 11
- Closed discs give their memory back
- Rows of silent warning pages can be skipped at once

"Play the film without its menu" is gone: with Java discs it could leave the screen black.

## 0.14.0

First public beta. The same as 0.13.28; below is what changed on the way there.

## 0.13.28

- Extras in standard definition and 4:3, in MPEG-2 or VC-1, are shown as 4:3 on every device; decoders of TVs and projectors stretched them

## 0.13.27

- Menus without Java: touching a picture that stands for a choice made with the arrow keys moves the selection towards it

## 0.13.26

- Blu-ray films, extras and menu backgrounds in MPEG-2 play on devices without a decoder for it, as most phones; interlaced pictures are put together and 4:3 is shown as 4:3
- Slide shows with more than five seconds between the pictures no longer rush through

## 0.13.25

- VC-1 on Samsung phones: the built-in decoder is used, because the one of the phone left blocks standing where films fade
- Menus without Java: touching a picture that only decorates the menu no longer blocks the arrow keys

## 0.13.24

- After a 3D disc the home page is whole at once, not split for a moment

## 0.13.23

- Network drives with the old SMB 2.0, as in many routers: up to 3.6 times faster on Wi-Fi, because far more is asked for at once
- Closing a disc no longer says that it cannot be read

## 0.13.22

- 3D discs from a network drive: parts fetched ahead were thrown away before use and fetched again, up to 1.5 times the data on phones and far more on devices with little memory. Each part is fetched once now

## 0.13.21

- 3D: the last picture of a clip no longer has a grey second eye; seen on still notices in front of the film

## 0.13.20

- The log shows band, signal and speed of the Wi-Fi when a disc is opened and when the connection fails

## 0.13.19

- A menu that repeats one short clip no longer counts as a film: staying in it overwrote where you were in the film
- Devices with enough memory read 12 seconds ahead, not 6

## 0.13.18

- A network connection that gets stuck is replaced after 3 seconds, not 12; a sleeping drive still gets its time
- The log says when a connection was silent and how long the new one took

## 0.13.17

- Going in and out of menus many times no longer spoils the picture: the decoder starts anew when the next clip is made differently, and one failed start no longer switches the player to the system's own for good

## 0.13.16

- Menus that open their files with a folder and a name given apart start now; before, some discs stayed black
- The protection added in 0.11.0 was too strict and kept the menus of some discs from starting: they may read their own JAR files again, and name network permissions and loaders, which do nothing
- One thing that is refused no longer stops the whole menu
- Images with the older ISO 9660 file system only: files over 4 GB and names in capitals work
- Asking for the main menu while it is shown does nothing; before, some menus went blank
- Each disc converts its menu once more after this update

## 0.13.15

- One button to open a disc on this device instead of two that looked alike. On phones, folders with `BDMV` or `VIDEO_TS` are opened from the settings page

## 0.13.14

- Security: menu programs converted by an older version are not used again once the rules for them have changed; each disc converts its menu once more after this update
- Security: converted programs are told apart by a full fingerprint
- Security: a damaged or hostile disc can no longer make the player ask for endless memory through pictures, subtitles or DVD tables
- Security: two repairs from later versions of FFmpeg, for AC-3 sound and for cutting streams into pictures

## 0.13.13

- A settings page, on the start page and in the menu while playing: languages of sound, subtitles and disc menus, subtitles at the start, continuing films, length of jumps, skipping of intros, buffering, HDR, 3D, screen rate, sound output, sound delay and more
- Playback information shows what is playing: format, size, decoder, sound track, pictures per second, reading speed, use of processor and, where the device allows it, graphics chip. The drawing speed test is gone
- Converted menu programs are kept when the app is updated; until now every update made each disc convert its menu again
- TV: holding OK on the start page takes a film off the list; before, there was no way to do that with a remote

## 0.13.11

- TV: capitals can be locked when typing an account or password. Pressing the key once makes one capital, twice keeps them on
- Reading ahead no longer takes several times the memory of the pictures it holds; this could end playback of 4K films on devices with little memory
- Menu programs are converted on all processor cores, with a progress bar that stays until it is done
- TV: no more hint about skipping trailers when a disc starts, as what plays first is often no trailer
- 3D changes to 2D by itself, with a message, when the device is far too slow for it
- VC-1 films use the decoder chip also on devices that list it under a name of their own
- Says so plainly when the chip of a device has no 4K decoder
- When a decoder of the device fails, other ways of setting it up are tried before giving up; one that stops in the middle of a film is started again

## 0.13.4

- Blu-ray menus without Java (HDMV) can be touched, like DVD menus. Java menus (BD-J) only know a remote control and keep the arrow keys on the screen
- A touch where there is nothing to press shows or hides the arrow keys

## 0.12.0

- Bad networks: when the connection to a network drive fails, playback waits and goes on by itself, for up to ten minutes. The screen says what is happening, and closing the disc works at once
- A slow network is no longer taken for a broken one, or for a film that cannot be decoded. After running dry the player collects more before it goes on, and more again when it keeps happening
- The Wi-Fi does not save power while a film comes over it

## 0.11.2

- 3D: the choice between 2D and 3D only appears for 3D discs. The player asks when such a disc is opened, and it can be changed while it plays
- 3D discs that refused to start in 2D can now be watched in 2D

## 0.11.1

- Phones and tablets: the password of a network drive is hidden while you type it. Before, it could be read on the screen

## 0.11.0

Security. Earlier versions should only be used with discs you made or know.

- Menu programs (BD-J) from a disc can no longer reach files outside the disc's own folders, the player itself, other programs, native code, name servers or the network. Before, a hostile image could do everything the app may do
- Network drives: answers without a valid signature or encryption are refused once you have signed in, and a server that lets you in as a guest although you gave a password is refused
- Damaged or hostile images can no longer write outside their folder, fill the storage or keep the player busy forever
- FFmpeg 7.1.6; the 3D decoder no longer hangs on damaged films

## 0.10.2

- Asks the screen for the film's own picture rate (Android 11 and later)

## 0.10.1

- The log says what the device can decode, how much memory it has, and how many pictures came too late

## 0.10.0

- DVD-Video with its menus: buttons, moving and still menus, chapters, angles, sound tracks and subtitles
- MPEG-2 is decoded by the app, with interlaced pictures put together; MPEG and DVD LPCM sound
- Discs in a USB drive, without root
- Folders with `BDMV` or `VIDEO_TS`, on the device and on SMB drives; older images with ISO 9660 only; camera discs (AVCHD)
- DVD menus can be touched directly

## 0.9.0

First public version.

- New name: Moondisc
- Interface in English, Traditional and Simplified Chinese, Japanese, Korean, Spanish, French and German
- Every screen about network drives says that SMB 2 or 3 is needed
- Kodi add-on renamed to `context.moondisc`
