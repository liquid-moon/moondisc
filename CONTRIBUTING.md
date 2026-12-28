# Helping out

## Reporting a problem

Say which device and Android version, whether the disc's menu is HDMV or BD-J, and where the ISO is (on the device or an SMB drive). Attach the log: More, Share log. It holds the names of the disc and of the files on it, so read it before you post it.

**Never upload discs, films, menus, or programs taken from a disc.** Do not ask for decryption or for places to find films. Such issues are closed.

## Translating

Each language is one file: `app/src/main/res/values-<language>/strings.xml`. The English one is in `values`.

- Keep `%1$s`, `%2$d` and the like. The app fills them in; their order may change.
- Keep button texts short. TVs show them side by side.
- Keep "SMB" in every text about network drives.
- For a new language, copy the English file, add the language to `res/xml/languages.xml` and to the list in `tests/io/github/moondisc/Words.java`.

The present translations were made by machine. Corrections are welcome, even for a single word.

## Code

`tests/run.sh` must pass. New features should work with a remote control alone. By sending a change you agree to publish it under LGPL-2.1-or-later.
