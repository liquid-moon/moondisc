// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image; public class FilteredImageSource extends Source { private final ImageProducer p; private final ImageFilter f; public FilteredImageSource(ImageProducer p, ImageFilter f) { this.p = p; this.f = f; } public bdjrt.awt.Image image() { bdjrt.awt.Image i = p.image(); int[] s = {i.getWidth(null), i.getHeight(null)}; int[] o = f.apply(i.argb(0, 0, s[0], s[1]), s); return new bdjrt.awt.Image(s[0], s[1], o); } }
