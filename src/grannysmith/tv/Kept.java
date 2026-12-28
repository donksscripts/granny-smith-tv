package grannysmith.tv;

import android.content.Context;
import android.content.pm.PackageManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Shows noted by this app itself, for an app that does not report them. Kept on the TV; only a name is ever looked up. */
final class Kept {
    private static final Object LOCK = new Object();
    private static JSONArray saved(Context c) {
        try { return new JSONArray(c.getSharedPreferences("kept", 0).getString("shows", "[]")); } catch (JSONException e) { return new JSONArray(); }
    }

    /** Another try at a picture that could not be looked up before, once each time the app starts. */
    private static final Set<String> tried = Collections.synchronizedSet(new HashSet<>());
    static boolean retry(Context c) {
        JSONArray a = saved(c); boolean any = false;
        for (int i = 0; i < a.length(); i++) try {
            JSONObject o = a.getJSONObject(i); String t = o.getString("title");
            if (o.has("art") || !tried.add(t)) continue;
            String art = look(t, o.optInt("year"), o.optBoolean("series") || !o.optString("episode").isEmpty());
            if (art == null) continue;
            synchronized (LOCK) {
                JSONArray n = saved(c);
                for (int j = 0; j < n.length(); j++) if (n.getJSONObject(j).getString("title").equals(t)) n.getJSONObject(j).put("art", art);
                c.getSharedPreferences("kept", 0).edit().putString("shows", n.toString()).commit(); any = true;
            }
        } catch (JSONException ignored) {}
        return any;
    }

    private static String look(String title, int year, boolean series) {
        String art = null;
        try { art = series ? show(title, year) : film(title, year); }
        catch (Exception e) { android.util.Log.w("grannysmithtv", "picture not looked up: " + e); }
        return art;
    }

    static void add(Context c, String pkg, String title, String episode, int year, boolean series) {
        String art = null;
        synchronized (LOCK) { art = put(c, pkg, title, episode, year, series, null); }
        if (art != null) return;
        tried.add(title); art = look(title, year, series);
        if (art != null) synchronized (LOCK) { put(c, pkg, title, episode, year, series, art); }
    }

    /** Puts a show first, once, and returns the picture it already had. */
    private static String put(Context c, String pkg, String title, String episode, int year, boolean series, String art) {
        try {
            JSONArray old = saved(c), out = new JSONArray(); JSONObject o = new JSONObject();
            out.put(o);
            for (int i = 0; i < old.length() && out.length() < Shows.MAX; i++) {
                JSONObject x = old.getJSONObject(i);
                if (x.getString("title").equals(title) && x.getString("pkg").equals(pkg)) { if (art == null) art = x.optString("art", null); }
                else out.put(x);
            }
            o.put("pkg", pkg).put("title", title).put("episode", episode).put("year", year).put("series", series).put("when", System.currentTimeMillis()).putOpt("art", art);
            c.getSharedPreferences("kept", 0).edit().putString("shows", out.toString()).commit();
        } catch (JSONException e) { android.util.Log.w("grannysmithtv", "not kept: " + e); }
        return art;
    }

    static List<Shows.Show> read(Context c) {
        List<Shows.Show> out = new ArrayList<>(); JSONArray a = saved(c);
        for (int i = 0; i < a.length(); i++) try {
            JSONObject o = a.getJSONObject(i); Shows.Show s = new Shows.Show();
            s.pkg = o.getString("pkg"); s.title = o.getString("title"); s.detail = o.optString("episode"); s.when = o.getLong("when");
            s.id = -1_000_000L - (s.title.hashCode() & 0x7fffffffL); s.art = o.optString("art", null);
            if (s.art == null) s.art = banner(c, s.pkg);
            out.add(s);
        } catch (JSONException ignored) {}
        return out;
    }

    /** The app's own logo, for when there is no picture of the show. */
    private static String banner(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager(); android.content.pm.ApplicationInfo i = pm.getApplicationInfo(pkg, 0);
            int r = i.banner != 0 ? i.banner : i.icon;
            return r == 0 ? null : "android.resource://" + pkg + "/" + r;
        } catch (PackageManager.NameNotFoundException e) { return null; }
    }

    // ---- pictures ----

    static String show(String title, int year) throws IOException, JSONException {
        JSONArray a = new JSONArray(get("https://api.tvmaze.com/search/shows?q=" + enc(title)));
        JSONObject best = null; int off = 99;
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.getJSONObject(i).getJSONObject("show"); if (!same(s.optString("name"), title)) continue;
            String p = s.isNull("premiered") ? "" : s.optString("premiered");
            int d = year == 0 || p.length() < 4 ? 5 : Math.abs(Integer.parseInt(p.substring(0, 4)) - year);
            if (d < off) { off = d; best = s; }
        }
        if (best == null) return null;
        JSONArray m = new JSONArray(get("https://api.tvmaze.com/shows/" + best.getInt("id") + "/images"));
        String wide = null; int w = 0;
        for (int i = 0; i < m.length(); i++) {
            JSONObject o = m.getJSONObject(i); if (!"background".equals(o.optString("type"))) continue;
            JSONObject r = o.getJSONObject("resolutions").getJSONObject("original");
            int n = Math.min(1920, r.optInt("width")); if (n > w) { w = n; wide = r.getString("url"); }
        }
        if (w >= 1000) return wide;
        JSONObject poster = best.optJSONObject("image");
        return poster != null ? poster.optString("original", null) : wide;
    }

    static String film(String title, int year) throws IOException, JSONException {
        JSONObject q = new JSONObject(get("https://en.wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrlimit=5"
                + "&prop=pageimages%7Cdescription&piprop=original&pilicense=any&gsrsearch=" + enc(title + " film" + (year > 0 ? " " + year : "")))).optJSONObject("query");
        JSONObject pages = q == null ? null : q.optJSONObject("pages"); if (pages == null) return null;
        for (Iterator<String> k = pages.keys(); k.hasNext(); ) {
            JSONObject p = pages.getJSONObject(k.next()); String t = p.optString("title"), d = p.optString("description");
            if (!same(t.replaceFirst(" \\([^)]*film\\)$", ""), title) || !d.toLowerCase(Locale.ROOT).contains("film")) continue;
            if (year > 0 && !(t + d).contains("" + year) && !(t + d).contains("" + (year - 1)) && (t + d).matches(".*(19|20)\\d\\d.*")) continue;
            JSONObject o = p.optJSONObject("original"); if (o != null) return o.getString("source").replaceFirst("\\?.*", "");
        }
        return null;
    }

    private static boolean same(String a, String b) { return plain(a).equals(plain(b)); }
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replace("&", "and").replaceAll("[^\\p{L}\\p{N}]", ""); }
    private static String enc(String s) { return android.net.Uri.encode(s); }
    private static String get(String url) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(url).openConnection();
        u.setConnectTimeout(8000); u.setReadTimeout(12000); u.setRequestProperty("User-Agent", Art.AGENT);
        try (InputStream in = u.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384];
            for (int r; (r = in.read(b)) > 0; ) { o.write(b, 0, r); if (o.size() > 2_000_000) throw new IOException("too big"); }
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } finally { u.disconnect(); }
    }
}
