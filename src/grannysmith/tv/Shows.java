package grannysmith.tv;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import java.util.*;

/** What was watched, as each app reports it to the TV's Watch Next list. */
final class Shows {
    static final Uri URI = Uri.parse("content://android.media.tv/watch_next_program");
    static final int MAX = 12;

    static final class Show {
        long id, when, pos, length;
        String pkg, title, detail, art, link;
        String key() { return id + "|" + when + "|" + art + "|" + pos; }
    }

    /** Newest first. Reads without a selection: the TV refuses one from an ordinary app. */
    static List<Show> read(Context c) {
        List<Show> out = new ArrayList<>();
        String[] cols = {"_id", "package_name", "title", "episode_title", "season_display_number", "episode_display_number",
                "poster_art_uri", "thumbnail_uri", "intent_uri", "last_engagement_time_utc_millis",
                "last_playback_position_millis", "duration_millis", "browsable", "watch_next_type"};
        try (Cursor q = c.getContentResolver().query(URI, cols, null, null, null)) {
            while (q != null && q.moveToNext()) {
                if (!q.isNull(12) && q.getInt(12) == 0) continue;      // removed by the person
                if (!q.isNull(13) && q.getInt(13) == 3) continue;      // a watchlist entry, not something watched
                Show s = new Show();
                s.id = q.getLong(0); s.pkg = q.getString(1); s.title = text(q.getString(2));
                s.art = q.getString(6) != null ? q.getString(6) : q.getString(7);
                s.link = q.getString(8); s.when = q.getLong(9); s.pos = q.getLong(10); s.length = q.getLong(11);
                if (s.pkg == null) continue;
                List<String> d = new ArrayList<>();
                String se = text(q.getString(4)), ep = text(q.getString(5)), en = text(q.getString(3));
                if (!se.isEmpty() && !ep.isEmpty() && !ep.equals("0")) d.add("S" + se + " E" + ep);
                if (!en.isEmpty() && !en.equals(s.title)) d.add(en);
                long left = (s.length - s.pos) / 60000;
                if (s.pos > 0 && s.length > 0 && left > 0) d.add(left + " min left");
                s.detail = String.join("  ·  ", d);
                out.add(s);
            }
        } catch (RuntimeException e) {
            android.util.Log.w("grannysmithtv", "could not read what was watched", e);
        }
        Set<String> own = new HashSet<>(); for (Show s : out) own.add(s.pkg);
        for (Show s : Kept.read(c)) if (!own.contains(s.pkg)) out.add(s);     // should the app ever report its own, those win
        out.sort((a, b) -> Long.compare(b.when, a.when));
        Set<String> seen = new HashSet<>();
        out.removeIf(s -> !s.title.isEmpty() && !seen.add(s.pkg + "|" + s.title));   // one card a show
        return out;
    }

    /** For an app that has not shared anything watched yet: the row it publishes for home screens itself. */
    static final class Picks { String name = ""; final List<Show> shows = new ArrayList<>(); }
    /** Which of an app's rows to use, by the app's own id for it. Otherwise its first. */
    private static final Map<String, String> ROW = Map.of("app.smarttube.fdroid", "2");     // History

    static Map<String, Picks> picks(Context c) {
        Map<Long, String[]> rows = new TreeMap<>(); Map<Long, Picks> found = new TreeMap<>(); Map<String, Picks> out = new HashMap<>();
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://android.media.tv/channel"),
                new String[]{"_id", "package_name", "display_name", "internal_provider_id", "type"}, null, null, null)) {
            while (q != null && q.moveToNext()) if ("TYPE_PREVIEW".equals(q.getString(4)) && q.getString(1) != null)
                rows.put(q.getLong(0), new String[]{q.getString(1), text(q.getString(2)), text(q.getString(3))});
        } catch (RuntimeException e) { return out; }
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://android.media.tv/preview_program"),
                new String[]{"_id", "channel_id", "title", "short_description", "poster_art_uri", "thumbnail_uri", "intent_uri", "browsable"}, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String[] r = rows.get(q.getLong(1)); if (r == null || (!q.isNull(7) && q.getInt(7) == 0)) continue;
                Picks p = found.computeIfAbsent(q.getLong(1), k -> new Picks()); p.name = r[1];
                if (p.shows.size() >= MAX) continue;
                Show s = new Show(); s.id = -q.getLong(0); s.pkg = r[0]; s.title = text(q.getString(2)); s.detail = text(q.getString(3));
                s.art = q.getString(4) != null ? q.getString(4) : q.getString(5); s.link = q.getString(6);
                p.shows.add(s);
            }
        } catch (RuntimeException e) { return out; }
        for (Map.Entry<Long, Picks> e : found.entrySet()) {
            String[] r = rows.get(e.getKey());
            if (r[2].equals(ROW.get(r[0]))) out.put(r[0], e.getValue()); else out.putIfAbsent(r[0], e.getValue());
        }
        return out;
    }

    static List<Show> everything(List<Show> all) { return all.size() > MAX ? new ArrayList<>(all.subList(0, MAX)) : all; }

    static List<Show> of(List<Show> all, String pkg) {
        List<Show> out = new ArrayList<>();
        for (Show s : all) if (s.pkg.equals(pkg) && out.size() < MAX) out.add(s);
        return out;
    }

    private static String text(String s) { return s == null ? "" : s.trim(); }
}
