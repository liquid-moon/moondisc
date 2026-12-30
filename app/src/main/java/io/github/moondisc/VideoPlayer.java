// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.*; import android.os.*; import android.util.Log; import android.view.SurfaceHolder;
/** Plays the disc's clips underneath the menu. MediaPlayer is only touched on the main thread; the disc clock reads the position from its own thread. */
final class VideoPlayer implements DiscCore.Video, SurfaceHolder.Callback {
    interface Status { /** 3D was given up because the device is too slow. */ void slow(); /** The way two eyes share the screen has changed. */ void split(); void video(String problem); /** Type of the audio track now playing, as written on the disc. */ void audio(int type, boolean own); void note(String s); boolean stereo(); /** Where to send the sound undecoded, null = decode it here. */ AudioPump.Raw raw(); }
    private final Handler main = new Handler(Looper.getMainLooper()); private final SurfaceHolder holder; private final Status status; private volatile Udf disc;
    private MediaPlayer mp; private boolean surface, away, want, ready; private String stream; private long start; private int audio, audioType; private long first; private volatile AudioPump pump; private final boolean own = AudioDecoder.available(); private final Subs subs;
    private volatile int serial; private volatile long posAt = -1, posNs; private volatile boolean moving, ended;
    /** Time in the clip of the first picture the player was given, and the time that was asked for. */ private volatile long offset, asked; private boolean guess; private String indexOf; private byte[] index;
    VideoPlayer(SurfaceHolder h, Status s, Subs t) { subs = t; holder = h; status = s; h.addCallback(this); }
    void setDisc(Udf d) { disc = d; indexOf = null; final int id = ++serial; posAt = -1; moving = ended = false; main.post(new Runnable() { public void run() { release(); if (id == serial) stream = null; } }); }
    public void open(final String s, final long ms, final boolean playing, final int audioPid, final long firstStamp) {
        final int id = ++serial; posAt = -1; asked = ms; ended = moving = false; main.post(new Runnable() { public void run() { if (id != serial) return; boolean same = mp != null && ready && s.equals(stream) && (own || audio == audioPid) && ms <= 40 && offset == 0 && (mp.getCurrentPosition() <= 40 || mp.getDuration() > 0); first = firstStamp; boolean other = audio != audioPid; stream = s; audio = audioPid; start = ms; want = playing; if (same) { if (other) sound(); begin(id); } else prepare(); } });
    }
    public boolean audio(final int p) { if (!own) return false; main.post(new Runnable() { public void run() { if (p != audio) { audio = p; if (mp != null) sound(); } } }); return true; }
    /** Starts the app's own decoder for the chosen track. */
    private void sound() {
        if (pump != null) { pump.stop(); pump = null; } if (!own || stream == null || disc == null) return; try { TsSource t = new TsSource(disc, stream, audio, null, true); audioType = t.audioType(); status.audio(audioType, true); if (audioType == 0) return;
            pump = new AudioPump(disc, stream, t.audioPid(), audioType, first, new AudioPump.Mix() { public boolean stereo() { return status.stereo(); } }, new AudioPump.Clock() { public long position() { return picture(); } public boolean moving() { return moving; } }, new TrackOut(), new AudioPump.Log() { public void line(String s) { status.note(s); } }); pump.raw = status.raw(); Thread h = new Thread(pump, "disc-audio"); h.setPriority(Thread.MAX_PRIORITY); h.start(); } catch (Exception e) { status.note("sound: " + e); }
    }
    public void pause(final boolean on) { final int id = serial; main.post(new Runnable() { public void run() { if (id != serial) return; want = !on; if (mp != null && ready && !away) { sample(); if (want) mp.start(); else if (mp.isPlaying()) mp.pause(); sample(); } } }); }
    /** Holds the last picture for a moment: menus often start the same clip again right away. */
    public void close() { final int id = ++serial; posAt = -1; moving = ended = false; main.post(new Runnable() { public void run() { if (id == serial && mp != null && ready) try { if (mp.isPlaying()) mp.pause(); } catch (IllegalStateException ignored) { } } }); main.postDelayed(new Runnable() { public void run() { if (id == serial) { release(); stream = null; } } }, 1500); }
    /** For the disc: a jump lands on the key picture just before the asked time, but counts as having arrived. */
    public long position() { long p = picture(); return p < 0 ? p : Math.max(p, Math.min(asked, p + 6000)); }
    private long picture() { long p = posAt; return p < 0 ? p : moving ? p + Math.min(1000, (System.nanoTime() - posNs) / 1000000) : p; }
    public boolean finished() { return ended; }
    private void problem(String s) { Log.w("Moondisc", "video: " + s); posAt = -2; moving = false; stream = null; status.video(s); }
    private void prepare() {
        release(); if (!surface || away || stream == null || disc == null) return; final int id = serial; final MediaPlayer p = new MediaPlayer(); mp = p;
        try {
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()); p.setDisplay(holder); subs.clip(stream); TsSource src = new TsSource(disc, stream, audio, subs, own); if (own) sound(); else status.audio(src.audioType(), false); offset = 0; if (start > 40) jump(src); p.setDataSource(src);
            p.setOnErrorListener(new MediaPlayer.OnErrorListener() { public boolean onError(MediaPlayer q, int a, int b) { if (mp == q && !ready && offset > 0 && !guess) { guess = true; prepare(); } else if (mp == q) { release(); status.note("system player " + stream + " (" + a + ", " + b + ")"); problem(L.t("video_no")); } return true; } });
            p.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { public void onCompletion(MediaPlayer q) { if (mp == q) { moving = false; if (posAt >= 0) ended = true; } } });
            p.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { public void onPrepared(MediaPlayer q) { if (mp != q) return; ready = true; status.video(null); begin(serial); } });
            p.prepareAsync();
        } catch (Exception e) { release(); problem(e.toString()); }
    }
    /** Android cannot jump inside a disc clip (it reads all the way there, or refuses), so the clip is served from the right key picture instead. */
    private void jump(TsSource src) {
        try {
            if (!stream.equals(indexOf)) { String n = stream.substring(stream.lastIndexOf('/') + 1, stream.lastIndexOf('.')); index = null; indexOf = stream; index = disc.bytes("BDMV/CLIPINF/" + n + ".clpi"); }
            long[] e = index == null ? null : BdFiles.entry(index, first + start * 45 + 45); if (e == null || e[0] == 0) return; long t = src.startAt(e[0]); if (t < 0) return; offset = Math.max(1, (t - first) / 45); if (!guess) src.hideSize();
        } catch (Exception x) { status.note("index: " + x); }
    }
    /** Goes to the start position and plays. */
    private void begin(final int id) {
        final MediaPlayer p = mp; ended = false; if (offset > 0) { go(id); return; } if (start > 40 && p.getDuration() <= 0) { status.note("clip without index, playing from its start"); asked = 0; go(id); return; } if (start <= 40 && p.getCurrentPosition() <= 40) { go(id); return; }
        p.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() { public void onSeekComplete(MediaPlayer q) { q.setOnSeekCompleteListener(null); if (mp == q && id == serial) go(id); } }); if (Build.VERSION.SDK_INT >= 26) p.seekTo(start, MediaPlayer.SEEK_CLOSEST); else p.seekTo((int) start);
    }
    private void go(int id) { if (id != serial) return; if (want) mp.start(); sample(); main.removeCallbacks(watch); main.post(watch); }
    private void sample() { try { long p = offset + mp.getCurrentPosition(); posNs = System.nanoTime(); posAt = p; moving = mp.isPlaying(); } catch (IllegalStateException ignored) { } }
    private final Runnable watch = new Runnable() { public void run() { if (mp == null || !ready) return; if (posAt >= 0 && !ended) sample(); main.postDelayed(this, 200); } };
    private void release() { main.removeCallbacks(watch); ready = false; if (pump != null) { pump.stop(); pump = null; } if (mp != null) { MediaPlayer p = mp; mp = null; p.release(); } }
    /** Lets go of the picture; then runs what waits for that. */ void off(final Runnable then) { ++serial; posAt = -1; moving = ended = false; main.post(new Runnable() { public void run() { release(); stream = null; if (then != null) then.run(); } }); }
    private void leave() { if (mp != null) { long p = position(); if (p >= 0) start = p; posAt = p; moving = false; release(); } }
    void pauseAll() { away = true; leave(); } void resumeAll() { if (away) { away = false; if (mp == null) prepare(); } } void shutdown() { ++serial; release(); }
    /** For a player made after the surface. */ void surfaceNow(boolean there) { surface = there; }
    public void surfaceCreated(SurfaceHolder h) { surface = true; if (mp == null) prepare(); }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
    public void surfaceDestroyed(SurfaceHolder h) { surface = false; leave(); }
}
