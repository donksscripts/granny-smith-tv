package grannysmith.tv;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;
import java.util.regex.*;

/**
 * Stan does not tell the TV what was watched, so this reads the name off its show page when something is played.
 * Android only sends it Stan's events (res/xml/stan_watch.xml) and it never reads a window that is not Stan's.
 * It is separate from HomeWatch, which cannot read screens, so it can be switched off on its own.
 */
public class StanWatch extends AccessibilityService {
    static final String STAN = "au.com.stan.and";
    private static final Pattern EPISODE = Pattern.compile("S(\\d+)\\s*:?\\s*E(\\d+)"), YEAR = Pattern.compile("(19|20)\\d\\d");
    private final Handler h = new Handler(Looper.getMainLooper());

    private static final class Page { String title, episode = ""; int year; boolean series, started; }
    private Page page;
    private boolean played;         // something has been played from this page
    private long playing;           // when the player opened, 0 when it is not open

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || !STAN.contentEquals(String.valueOf(e.getPackageName()))) return;
        String cls = String.valueOf(e.getClassName());
        if (!cls.endsWith("Activity")) return;      // a menu or message inside the screen already open
        h.removeCallbacksAndMessages(null);
        if (cls.endsWith(".PlayerActivity")) {
            playing = SystemClock.elapsedRealtime(); played = true;
            if (page == null) return;      // played from somewhere that does not show a name
            if (page.started) keep();
            else h.postDelayed(() -> { if (!MainActivity.front && inStan() != null) keep(); }, 120_000);   // not for a trailer or a quick look
            return;
        }
        playing = 0;
        if (cls.endsWith(".AdaptiveDetailsActivity")) { looks = 0; found = 0; h.postDelayed(this::again, 700); }
        else { page = null; played = false; }
    }

    private AccessibilityNodeInfo inStan() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        return r != null && STAN.contentEquals(String.valueOf(r.getPackageName())) ? r : null;
    }

    private int looks, found;
    /** The page can take ten seconds to show its buttons. Looks until they are there, once more after, then stops. */
    private void again() {
        if (MainActivity.front) return;
        look();
        if (page != null && (page.started || !page.episode.isEmpty())) found++;
        if (found < 2 && ++looks < 40) h.postDelayed(this::again, found == 0 ? 1500 : 4000);
    }

    private void look() {
        setServiceInfo(getServiceInfo());       // drops Android's saved copy of the page, which can be from before it finished loading
        AccessibilityNodeInfo root = inStan(); if (root == null) return;
        Page p = new Page();
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(STAN + ":id/title_view")) if (p.title == null) p.title = words(n, 0);
        if (p.title == null) return;
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(STAN + ":id/vg_sub_info"))
            for (int i = 0; i < n.getChildCount(); i++) {
                String s = words(n.getChild(i), 0); if (s == null) continue;
                Matcher m = YEAR.matcher(s); if (p.year == 0 && m.find()) p.year = Integer.parseInt(m.group());
                if (s.contains("Season")) p.series = true;
            }
        List<String> all = new java.util.ArrayList<>(); collect(root, all, 0);      // the buttons are drawn in a way that a search by text misses
        for (String b : all) {
            boolean on = b.startsWith("Resume"); if ((!on && !b.startsWith("Play")) || b.length() > 24) continue;
            Matcher m = EPISODE.matcher(b);
            if (m.find()) { p.episode = "S" + m.group(1) + " E" + m.group(2); p.series = true; }
            p.started = on; break;
        }
        if (page == null || !page.title.equals(p.title)) played = false;
        boolean changed = page == null || !page.title.equals(p.title) || !page.episode.equals(p.episode) || page.started != p.started;
        page = p;
        if (changed && played && p.started) keep();      // back from watching: the page now says where it is up to
    }

    /** The first words in a part of the page. A show's name is often a picture, with the name as its description. */
    private static String words(AccessibilityNodeInfo n, int deep) {
        if (n == null || deep > 5) return null;
        for (CharSequence s : new CharSequence[]{n.getText(), n.getContentDescription()}) if (s != null && s.toString().trim().length() > 0) return s.toString().trim();
        for (int i = 0; i < n.getChildCount(); i++) { String s = words(n.getChild(i), deep + 1); if (s != null) return s; }
        return null;
    }

    private static void collect(AccessibilityNodeInfo n, List<String> out, int deep) {
        if (n == null || deep > 25 || out.size() > 60) return;
        for (CharSequence s : new CharSequence[]{n.getText(), n.getContentDescription()}) if (s != null) out.add(s.toString().trim());
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), out, deep + 1);
    }

    private void keep() {
        Page p = page; if (p == null) return;
        new Thread(() -> Kept.add(this, STAN, p.title, p.episode, p.year, p.series)).start();
    }

    @Override public boolean onUnbind(android.content.Intent i) { h.removeCallbacksAndMessages(null); return super.onUnbind(i); }
    @Override public void onInterrupt() {}
}
