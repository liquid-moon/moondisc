// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
public interface ImageConsumer { int RANDOMPIXELORDER = 1, TOPDOWNLEFTRIGHT = 2, COMPLETESCANLINES = 4, SINGLEPASS = 8, SINGLEFRAME = 16, IMAGEERROR = 1, SINGLEFRAMEDONE = 2, STATICIMAGEDONE = 3, IMAGEABORTED = 4;
    void setDimensions(int w, int h); void setProperties(java.util.Hashtable<?, ?> p); void setColorModel(ColorModel m); void setHints(int h); void setPixels(int x, int y, int w, int h, ColorModel m, byte[] b, int off, int scan); void setPixels(int x, int y, int w, int h, ColorModel m, int[] b, int off, int scan); void imageComplete(int status); }
