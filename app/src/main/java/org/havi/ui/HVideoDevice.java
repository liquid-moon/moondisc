/*
 * This file is part of libbluray
 * Copyright (C) 2010  William Hahne
 * Copyright (C) 2019  Petri Hintukainen <phintuka@users.sourceforge.net>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library. If not, see
 * <http://www.gnu.org/licenses/>.
 */

package org.havi.ui;

import org.blurayx.s3d.ui.HVideoConfigTemplateS3D;
import org.blurayx.uhd.ui.HVideoConfigurationTemplateUHD;

public class HVideoDevice extends HScreenDevice {
    protected HVideoDevice() {
        boolean is_p6 = isProfile6();
        boolean is_p5 = isProfile5();
        int length = HScreenConfigTemplate.defaultConfig.length;
        hvcArray = new HVideoConfiguration[length];
        for (int i = 0; i < length; i++) {
            HVideoConfigTemplate hvct;
            if (is_p6) {
                hvct = new HVideoConfigurationTemplateUHD();
            } else if (is_p5) {
                hvct = new HVideoConfigTemplateS3D();
            } else {
                hvct = new HVideoConfigTemplate();
            }
            HScreenConfigTemplate.initDefaultConfigTemplate(hvct, i);
            hvcArray[i] = new HVideoConfiguration(hvct);
        }
        hvc = hvcArray[0];
    }

    public HVideoConfiguration[] getConfigurations() {
        return hvcArray;
    }

    public HVideoConfiguration getDefaultConfiguration() {
        return hvcArray[0];
    }

    public HVideoConfiguration getBestConfiguration(HVideoConfigTemplate hvct) {
        int score = -1;
        HVideoConfiguration hvc = null;
        for (int i = 0; i < hvcArray.length; i++)
            if (hvct.match(hvcArray[i]) > score)
                hvc = hvcArray[i];
        return planes(hvc, hvct);
    }

    public HVideoConfiguration getBestConfiguration(HVideoConfigTemplate hvcta[]) {
        int score = -1;
        HVideoConfiguration hvc = null;
        HVideoConfigTemplate by = null;
        for (int i = 0; i < hvcArray.length; i++) 
            for (int j = 0; j < hvcta.length; j++)
                if (hvcta[j].match(hvcArray[i]) > score) {
                    hvc = hvcArray[i];
                    by = hvcta[j];
                }
        return planes(hvc, by);
    }

    /** Moondisc: this configuration with the planes a 3D disc asked for. */
    private synchronized HVideoConfiguration planes(HVideoConfiguration c, HVideoConfigTemplate wish) {
        Object want = wish == null || c == null || !isProfile5() ? null : HScreenConfigTemplate.planes(wish);
        if (want == null) return c;
        for (int i = 0; i < with3d.size(); i++) { HVideoConfiguration x = (HVideoConfiguration) with3d.get(i); if (x.getPixelResolution().equals(c.getPixelResolution()) && x.getPixelAspectRatio().equals(c.getPixelAspectRatio()) && want == x.getConfigTemplate().getPreferenceObject(HVideoConfigTemplateS3D.S3D)) return x; }
        HVideoConfigTemplateS3D t = new HVideoConfigTemplateS3D(); ((HScreenConfigTemplate) t).copy(c.getConfigTemplate()); t.setPreference(HVideoConfigTemplateS3D.S3D, want, HScreenConfigTemplate.REQUIRED);
        HVideoConfiguration n = new HVideoConfiguration(t); with3d.add(n); return n;
    }
    private final java.util.ArrayList with3d = new java.util.ArrayList();

    public HVideoConfiguration getCurrentConfiguration() {
        return hvc;
    }

    public boolean setVideoConfiguration(HVideoConfiguration hvc)
            throws SecurityException, HPermissionDeniedException, HConfigurationException {
        this.hvc = hvc;
        return true;
    }

    public Object getVideoSource() throws SecurityException, HPermissionDeniedException {
        org.videolan.Logger.unimplemented(HVideoDevice.class.getName(), "getVideoSource");
        throw new HPermissionDeniedException();
    }

    public Object getVideoController() throws SecurityException, HPermissionDeniedException {
        org.videolan.Logger.unimplemented(HVideoDevice.class.getName(), "getVideoController");
        throw new HPermissionDeniedException();
    }

    public static final HVideoConfiguration NOT_CONTRIBUTING = null;
    private HVideoConfiguration[] hvcArray;
    private HVideoConfiguration hvc;
}
