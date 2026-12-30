// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

/** What the app's own controls need from the player of a disc, whatever kind of disc it is. */
abstract class Core {
    abstract DiscCore.State state();
    /** One press of the disc's remote: 0 to 9, or the numbers in Ui. */ abstract void key(int k);
    abstract void userPause(boolean on);
    abstract void userSeek(long ms);
    abstract void chooseAudio(int n);
    /** 0 = off. */ abstract void chooseSubtitle(int n);
    /** Plays the film without the disc's menu; false when there is none. */ abstract boolean playMain();
    /** Everything the player needs to go on here another day, as set-top players keep it: the place, the registers and which command is running. Null when nothing can be kept: outside of a film, and on BD-J discs, where only the disc's own program knows what it was doing. Those keep the place themselves if their makers wanted it. */
    String saved() { return null; }
    abstract void stop();
    abstract String about();
    abstract int currentPlaylist();
    /** Whether there is something to choose on the screen; null = go by what is drawn. */ Boolean menu() { return null; }
    /** Whether its menus know places on the screen. The programs of BD-J discs only know keys. */ boolean places() { return true; }
    /** A touch on the 1920 x 1080 plane. True when something was there. */ boolean point(float x, float y) { return false; }
}
