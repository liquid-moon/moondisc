// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.os.Process; import android.os.SystemClock; import java.io.*;
/** How busy the processor and the graphics chip are, for the playback information. */
final class Load {
    private long cpuAt, cpuUsed; private String gpu; private boolean looked;
    /** Share of all processor cores used by this app in percent since the last call, -1 = not known yet. Android does not tell apps about the rest of the system. */
    int cpu() { long at = SystemClock.elapsedRealtime(), used = Process.getElapsedCpuTime(), dt = at - cpuAt, du = used - cpuUsed; boolean first = cpuAt == 0; cpuAt = at; cpuUsed = used; return first || dt <= 0 ? -1 : percent(du, dt * Runtime.getRuntime().availableProcessors()); }
    /** Where makers of graphics chips put the number. Many devices do not let apps read it. */
    private static final String[] PLACES = {"/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "/sys/class/kgsl/kgsl-3d0/gpubusy", "/sys/kernel/gpu/gpu_busy", "/sys/kernel/ged/hal/gpu_utilization", "/sys/module/ged/parameters/gpu_loading", "/sys/class/misc/mali0/device/utilization", "/sys/class/misc/mali0/device/utilisation", "/sys/class/devfreq/gpufreq/gpu_load"};
    /** Use of the graphics chip by everything on the device in percent, -1 = the device does not say. */
    int gpu() {
        if (!looked) { looked = true; for (String p : PLACES) if (line(p) != null) { gpu = p; break; } } if (gpu == null) return -1; String s = line(gpu); if (s == null) return -1;
        long[] n = numbers(s); if (n.length == 0) return -1; if (!gpu.endsWith("/gpubusy")) return n[0] > 100 ? -1 : (int) n[0]; return n.length < 2 || n[1] == 0 ? 0 : percent(n[0], n[1]);
    }
    static int percent(long part, long of) { return of <= 0 ? 0 : (int) Math.max(0, Math.min(100, Math.round(part * 100.0 / of))); }
    static long[] numbers(String s) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{1,15}").matcher(s); long[] a = new long[4]; int n = 0; while (n < 4 && m.find()) a[n++] = Long.parseLong(m.group()); return java.util.Arrays.copyOf(a, n); }
    private static String line(String path) { try { BufferedReader r = new BufferedReader(new FileReader(path)); try { String s = r.readLine(); return s == null || numbers(s).length == 0 ? null : s; } finally { r.close(); } } catch (IOException e) { return null; } catch (RuntimeException e) { return null; } }
}
