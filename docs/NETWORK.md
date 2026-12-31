# Network drives (SMB)

Moondisc reads network drives over SMB, versions 2.0 to 3.0.2, with signing and encryption. FTP, NFS, WebDAV, DLNA and SMB 1 are not supported.

## Share a folder

- **Windows**: right-click the folder, Properties, Sharing, Share. Sign in from Moondisc with your Windows account name and its password. A PIN does not work.
- **macOS**: System Settings, General, Sharing, File Sharing. Under Options, turn on "Share files and folders using SMB" and tick your account.
- **NAS**: turn on the SMB service (also called CIFS, Samba or Windows file sharing) and set the lowest version to SMB 2.
- **Router with a USB port**: look for Samba, SMB or "network neighbourhood" in the USB settings, not FTP or media server. Choose SMB 2 if the version can be chosen.

## Add it in Moondisc

1. Choose **Network (SMB)**, then **Add an SMB network drive**.
2. On a TV the app looks for drives by itself. On a phone, or if nothing is found, type the IP address or the name of the computer, NAS or router. The name of a shared folder can follow after a slash.
3. Sign in, or choose Guest if the drive allows it.

## When it does not work

| Message | What to check |
|---|---|
| Cannot connect (the reason of the system follows in brackets) | Both devices on the same network? File sharing on? A firewall may block port 445. Some guest Wi-Fi networks keep devices apart. |
| Only speaks the old SMB 1 | Turn on SMB 2 or newer in the settings of the router or NAS. |
| Wrong account or password | On Windows use the account's password, not the PIN. |
| No list of shared folders | Add the folder's name after the address. |
| No more connections allowed | Many routers count connections for all devices together, and some allow only five. Raise the number in the settings for SMB or Samba, or disconnect other devices. Connections that were cut off may count for some minutes. |
| Playback stops to load | Ultra HD discs can need more than 100 Mbps. Use a cable or 5 GHz Wi-Fi. Playback information (under More) shows the reading speed. |
