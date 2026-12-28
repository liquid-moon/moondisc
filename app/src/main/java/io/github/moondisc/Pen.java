// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** Drawing surface for Ui, in device-independent units. */
interface Pen {
    float width(); float height(); void rect(float x, float y, float w, float h, float r, int color); /** Vertical blend. */ void fade(float x, float y, float w, float h, int top, int bottom);
    /** align: 0 left, 1 centre, 2 right; y = baseline. */ void text(String s, float x, float y, float size, int color, int align, boolean bold); float measure(String s, float size, boolean bold);
    void poly(float[] xy, int color); void ring(float cx, float cy, float r, float stroke, int color); boolean image(String path, float x, float y, float w, float h, float r); void clip(float x, float y, float w, float h); void unclip();
}
