// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
public abstract class ColorModel { private static final ColorModel RGB = new DirectColorModel(32, 0xFF0000, 0xFF00, 0xFF, 0xFF000000); public static ColorModel getRGBdefault() { return RGB; } public abstract int getRGB(int p); public boolean hasAlpha() { return true; } public int getTransparency() { return hasAlpha() ? 3 : 1; } public int getPixelSize() { return 32; } }
