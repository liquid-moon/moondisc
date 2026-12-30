// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.content.*; import java.io.*; import java.util.*; import org.json.*;
/** Recently played discs and where each was left. */
final class Library {
    private final SharedPreferences store; private final File pictures; private final List<Ui.Recent> list = new ArrayList<Ui.Recent>();
    Library(Context c) { store = c.getSharedPreferences("library", 0); pictures = new File(c.getFilesDir(), "covers"); pictures.mkdirs(); try { JSONArray a = new JSONArray(store.getString("recent", "[]")); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Ui.Recent r = new Ui.Recent(); r.uri = o.getString("uri"); r.name = o.getString("name"); r.picture = o.optString("picture", null); r.pos = o.optLong("pos"); r.dur = o.optLong("dur"); r.when = o.optLong("when"); r.playlist = o.optInt("playlist", -1); r.place = o.optString("place", null); list.add(r); } } catch (JSONException ignored) { } }
    synchronized List<Ui.Recent> all() { return new ArrayList<Ui.Recent>(list); }
    synchronized void save() { try { JSONArray a = new JSONArray(); for (Ui.Recent r : list) { JSONObject o = new JSONObject().put("uri", r.uri).put("name", r.name).put("pos", r.pos).put("dur", r.dur).put("when", r.when).put("playlist", r.playlist); if (r.place != null) o.put("place", r.place); if (r.picture != null) o.put("picture", r.picture); a.put(o); } store.edit().putString("recent", a.toString()).apply(); } catch (JSONException ignored) { } }
    synchronized Ui.Recent find(String uri) { for (Ui.Recent x : list) if (x.uri.equals(uri)) return x; return null; }
    synchronized Ui.Recent add(String uri, String name) { Ui.Recent r = null; for (Ui.Recent x : list) if (x.uri.equals(uri)) r = x; if (r == null) { r = new Ui.Recent(); r.uri = uri; } list.remove(r); list.add(0, r); r.name = name; r.when = System.currentTimeMillis(); while (list.size() > 60) remove(list.get(list.size() - 1)); save(); return r; }
    synchronized void remove(Ui.Recent r) { list.remove(r); if (r.picture != null) new File(r.picture).delete(); save(); }
    /** Title and cover that the disc itself carries, if any. */
    static String[] about(File root) {
        String name = null, cover = null; long best = 0; File dl = new File(root, "BDMV/META/DL"); File[] f = dl.listFiles(); if (f != null) { Arrays.sort(f); int rank = -1; for (File x : f) { String n = x.getName().toLowerCase(Locale.ROOT); if (n.startsWith("bdmt_") && n.endsWith(".xml")) try { int k = n.contains("zho") ? 2 : n.contains("eng") ? 1 : 0; if (k <= rank) continue; String s = new String(BdFiles.read(x), "UTF-8"); int a = s.indexOf("<di:name>"), b = s.indexOf("</di:name>"); if (a >= 0 && b > a) { String t = s.substring(a + 9, b).replace("&amp;", "&").replace("&apos;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").trim(); if (t.length() > 0) { name = t; rank = k; } } } catch (IOException ignored) { } else if ((n.endsWith(".jpg") || n.endsWith(".png")) && x.length() > best) { best = x.length(); cover = x.getPath(); } } } return new String[]{name, cover};
    }
    void cover(Ui.Recent r, String from) { if (from == null) return; try { File to = new File(pictures, Integer.toHexString(r.uri.hashCode()) + from.substring(from.lastIndexOf('.'))); FileOutputStream o = new FileOutputStream(to); try { o.write(BdFiles.read(new File(from))); } finally { o.close(); } r.picture = to.getPath(); save(); } catch (IOException ignored) { } }
}
