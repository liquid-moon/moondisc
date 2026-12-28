// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
public interface ImageObserver { int WIDTH = 1, HEIGHT = 2, PROPERTIES = 4, SOMEBITS = 8, FRAMEBITS = 16, ALLBITS = 32, ERROR = 64, ABORT = 128; boolean imageUpdate(bdjrt.awt.Image i, int flags, int x, int y, int w, int h); }
