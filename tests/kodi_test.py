"""The Kodi add-on, without Kodi: which paths it accepts and what it hands over."""
import os, sys, types
calls=[]
def mod(n,**k): m=types.ModuleType(n); m.__dict__.update(k); sys.modules[n]=m
apps=['io.github.moondisc']
class P:
    def isPlaying(s): return False
class D:
    def ok(s,a,b): calls.append(('dialog',b))
class A:
    def getAddonInfo(s,x): return 'n'
    def getLocalizedString(s,x): return x
mod('xbmc',executebuiltin=lambda x:calls.append(x),Player=P); mod('xbmcaddon',Addon=A); mod('xbmcgui',Dialog=D); mod('xbmcvfs',listdir=lambda p:(list(apps),[]),translatePath=lambda p:p.replace('special://home','/sdcard'))
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '../kodi/context.moondisc'))
from resources.lib import link
class I:
    def __init__(s,p): s.p=p
    def getPath(s): return s.p
    def getVideoInfoTag(s): return None
c={'smb://bob:p%40ss@nas/ISO/A, B (3D) 電影.iso':'smb://nas/ISO/A, B (3D) 電影.iso','bluray://udf%3a%2f%2fsmb%253a%252f%252fu%253ap%2540nas%252fISO%252fx.iso%2f/BDMV/PLAYLIST/00800.mpls':'smb://nas/ISO/x.iso','bluray://smb%3a%2f%2fnas%2fISO%2fx.iso/':'smb://nas/ISO/x.iso','/storage/AB-12/f.ISO':'/storage/AB-12/f.ISO','nfs://h/x.iso':None,'smb://h/s/a.mkv':None}
for k, v in c.items():
    r = link.source(k); print('ok  ' if r == v else 'FAIL', k, '->', r); assert r == v
link.run(I(list(c)[0])); print(calls[-1]); assert 'p%40ss' not in calls[-1] and 'bob' not in calls[-1]
apps[:]=['org.x']; link.run(I(list(c)[0])); print(calls[-1]); link.run(I('nfs://h/x.iso')); print(calls[-1])
