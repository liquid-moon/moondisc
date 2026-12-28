# SPDX-License-Identifier: GPL-2.0-or-later
from urllib.parse import quote, unquote

import xbmc
import xbmcaddon
import xbmcgui
import xbmcvfs

PACKAGE = 'io.github.moondisc'
MIME = 'application/x-iso9660-image'


def source(path):
    """The ISO behind a Kodi path, without any account; None if Moondisc cannot open it."""
    for _ in range(3):  # bluray://udf%3a%2f%2f<iso>%2f/BDMV/... wraps the real path
        scheme, sep, rest = path.partition('://')
        if not sep or scheme.lower() not in ('bluray', 'udf', 'iso9660'):
            break
        path = unquote(rest.split('/', 1)[0]).rstrip('/')
    if path.startswith('special://'):
        path = xbmcvfs.translatePath(path)
    if not path.lower().endswith('.iso'):
        return None
    if path.lower().startswith('smb://'):
        host, slash, rest = path[6:].partition('/')
        return 'smb://' + host.rpartition('@')[2] + slash + rest
    return path if path.startswith('/') else None


def installed():
    try:
        folders, files = xbmcvfs.listdir('androidapp://sources/apps/')
    except RuntimeError:
        return True
    names = [n.strip('/') for n in folders + files]
    return not names or any(n == PACKAGE or n.startswith(PACKAGE + '.') for n in names)


def run(item):
    addon = xbmcaddon.Addon()
    path = item.getPath() or ''
    info = item.getVideoInfoTag()
    if not source(path) and info:
        path = info.getFilenameAndPath() or path
    found = source(path)
    if not found:
        xbmcgui.Dialog().ok(addon.getAddonInfo('name'), addon.getLocalizedString(32002))
        return
    if not installed():
        xbmcgui.Dialog().ok(addon.getAddonInfo('name'), addon.getLocalizedString(32003))
        return
    if xbmc.Player().isPlaying():
        xbmc.Player().stop()
    uri = 'moondisc://open?src=' + quote(found, safe='')
    xbmc.executebuiltin('StartAndroidActivity("%s","android.intent.action.VIEW","%s","%s")' % (PACKAGE, MIME, uri))
