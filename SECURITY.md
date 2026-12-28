# Security

## Reporting a problem

Please do not open a public issue. Use **Security → Report a vulnerability** on the GitHub page of this project, and say which version you used and how the problem can be repeated. Do not attach discs or parts of films.

Only the newest version gets corrections.

## What the player trusts

A disc image is a file from somewhere, and a Blu-ray menu can be a program. Moondisc treats both as untrusted:

- **Menu programs (BD-J)** are converted on the device before they run. The converter lets them name only the classes that a disc player offers, and sends every call that opens a file, finds a class or uses reflection through a check (`org/videolan/Fence.java`). They may use the menu files of their own disc and the folder for saved settings, which all discs share. They get no network, no name server, no other programs, no native code and no access to the player.
- **File systems, DVD structures and films** are checked for sizes and loops. Sound and films are decoded by the device, or by FFmpeg and edge264.
- **Network drives (SMB 2 and 3)**: after signing in, every answer must be signed or encrypted. The film data itself is only signed when the server requires it, because signing is slow; somebody in your network could change it, but not read your password. The password is kept with a key from the Android Keystore.

## Limits

- The check for menu programs works inside the app, not in a process of its own. It is a strong fence, not a wall: a mistake in it would give a program the rights of the app. Prefer images from sources you trust, and allow access to all files only if you need it.
- A menu program can still use up memory or time, or freeze its own menu.
- In a network you do not trust, a false server can receive a sign-in attempt and try to guess a weak password from it. This lies in the SMB protocol.

`tests/disc/Hostile.java` holds the attacks that the check is tested with. New ideas for that list are welcome.
