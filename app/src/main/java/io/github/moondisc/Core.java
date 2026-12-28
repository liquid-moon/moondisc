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
    abstract void stop();
    abstract String about();
    abstract int currentPlaylist();
    /** Whether there is something to choose on the screen; null = go by what is drawn. */ Boolean menu() { return null; }
    /** A touch on the 1920 x 1080 plane. True when something was there. May take a second. */ boolean point(float x, float y) { return false; }
}
