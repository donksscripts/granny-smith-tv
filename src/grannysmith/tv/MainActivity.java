package grannysmith.tv;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.database.ContentObserver;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int COLS = 5, TOP = 0, SHOWS = 1, APPS = 2;
    static final float REST = 0.92f;
    static final Intent INPUTS = new Intent().setClassName("com.vt.tv.input", "com.vt.tv.input.view.activity.MainActivity");

    static final class App { String pkg, name; ComponentName open; Bitmap art; }

    private float d;
    private List<String> first;            // res/values/config.xml
    private Set<String> nameInPicture;
    private FrameLayout page, info, grid;
    private ImageView backA, backB;
    private TextView heading, title, detail, play;
    private Bar bar; private Dots dots;
    private final List<Tile> tiles = new ArrayList<>(), top = new ArrayList<>();
    private List<Shows.Show> all = new ArrayList<>(), shown = new ArrayList<>();
    private List<App> apps = new ArrayList<>();
    private Map<String, Shows.Picks> picks = new HashMap<>();
    private volatile long picksAt = -1_000_000;
    private String head = "", infoKey = null, filter, appsKey = "", showsKey = "", backKey;
    private int zone = SHOWS, col, app, topAt;
    private boolean touched;
    private float scale = 1f;
    private Art art;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final PathInterpolator ease = new PathInterpolator(0.2f, 0.7f, 0.1f, 1f);
    private final Runnable follow = this::followApp, reread = this::load, turn = this::turnPage;
    private int turns;
    private final ContentObserver changes = new ContentObserver(h) {
        @Override public void onChange(boolean self) { h.removeCallbacks(reread); h.postDelayed(reread, 400); }
    };

    int dp(float v) { return Math.round(v * d); }

    /** A picture with rounded corners. Laid out at its focused size and shown a little smaller at rest,
     *  so the one you are on is drawn pixel for pixel. */
    static final class Tile extends View {
        Bitmap pic; String label = ""; boolean on; final float r;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF();
        Tile(Context c, float radius, float textPx) {
            super(c); r = radius; t.setColor(0xE6FFFFFF); t.setTextSize(textPx); t.setTextAlign(Paint.Align.CENTER);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
            });
            setClipToOutline(true); setScaleX(REST); setScaleY(REST);
        }
        void set(Bitmap b) { pic = b; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            b.set(0, 0, getWidth(), getHeight());
            if (pic != null) c.drawBitmap(pic, null, b, p);
            else {
                c.drawColor(0xFF242A36);
                String s = android.text.TextUtils.ellipsize(label, new android.text.TextPaint(t), getWidth() * .86f, android.text.TextUtils.TruncateAt.END).toString();
                c.drawText(s, getWidth() / 2f, getHeight() / 2f - (t.ascent() + t.descent()) / 2, t);
            }
            if (on) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6); p.setColor(0xF2FFFFFF);
                c.drawRoundRect(3, 3, getWidth() - 3, getHeight() - 3, r - 3, r - 3, p); p.setStyle(Paint.Style.FILL);
            }
        }
    }

    /** How far through the show you are. */
    static final class Bar extends View {
        float at; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), y = getHeight(), r = y / 2;
            p.setColor(0x59FFFFFF); c.drawRoundRect(0, 0, w, y, r, r, p);
            p.setColor(0xFFFFFFFF); c.drawRoundRect(0, 0, Math.max(y, w * Math.min(1, at)), y, r, r, p);
        }
    }

    /** Which of the shows the big picture is on. Drawn from the right. */
    static final class Dots extends View {
        int n, at; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Dots(Context c) { super(c); }
        void set(int count, int now) { if (count != n || now != at) { n = count; at = now; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            if (n < 2) return;
            float r = getHeight() / 2f, step = r * 4;
            for (int i = 0; i < n; i++) {
                p.setColor(i == at ? 0xFFFFFFFF : 0x66FFFFFF);
                c.drawCircle(getWidth() - r - (n - 1 - i) * step, r, i == at ? r : r * .8f, p);
            }
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        first = Arrays.asList(getResources().getStringArray(R.array.first_apps));
        nameInPicture = new HashSet<>(Arrays.asList(getResources().getStringArray(R.array.name_in_picture)));
        d = getResources().getDisplayMetrics().widthPixels / 960f;      // the layout is drawn for 960 x 540
        art = new Art(this, dp(960), dp(540), d);
        FrameLayout root = new FrameLayout(this);
        backA = back(root); backB = back(root);
        page = box(root);
        info = box(page);
        heading = label(info, 48, 176, 600, 14, 0xCCFFFFFF, "sans-serif-medium");
        title = label(info, 48, 195, 680, 32, 0xFFFFFFFF, "sans-serif-medium");
        detail = label(info, 48, 241, 640, 14, 0xCCFFFFFF, "sans-serif");
        play = label(page, 48, 271, 104, 14, 0xFF000000, "sans-serif-medium");
        play.getLayoutParams().height = dp(32); play.setGravity(Gravity.CENTER); play.setIncludeFontPadding(false);
        bar = new Bar(this); place(info, bar, 168, 285, 180, 4);
        dots = new Dots(this); place(page, dots, 712, 303, 200, 6);
        FrameLayout below = new FrameLayout(this);        // the apps scroll inside this; everything above stays put
        page.addView(below, new FrameLayout.LayoutParams(dp(960), dp(226))); below.setTranslationY(dp(314));
        below.setClipBounds(new Rect(0, 0, dp(960), dp(226)));
        grid = box(below);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm a"); clock.setFormat24Hour("HH:mm");
        style(clock, 15, 0xE6FFFFFF, "sans-serif-medium"); 
        place(page, clock, 48, 24, 120, 24);      // on the left: pictures carry their badges top right
        // Out of sight until you go up to them. The inputs screen is this maker's own, so the button is only there with it.
        boolean inputs = getPackageManager().resolveActivity(INPUTS, 0) != null;
        for (String n : inputs ? new String[]{"Inputs", "Settings"} : new String[]{"Settings"}) {
            Tile t = new Tile(this, dp(14), dp(13)); t.label = n; t.setAlpha(0f); top.add(t);
        }
        for (int i = 0; i < top.size(); i++) place(page, top.get(i), 820 - (top.size() - 1 - i) * 96, 21, 92, 30);
        setContentView(root);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (checkSelfPermission("android.permission.READ_TV_LISTINGS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.READ_TV_LISTINGS"}, 1);
        art.tidy();
    }

    private ImageView back(FrameLayout root) {
        ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.FIT_XY); v.setVisibility(View.INVISIBLE);
        root.addView(v, new FrameLayout.LayoutParams(-1, -1)); return v;
    }
    private FrameLayout box(ViewGroup in) {
        FrameLayout f = new FrameLayout(this) { @Override public boolean hasOverlappingRendering() { return false; } };   // so a fade never draws the whole box to one side first
        f.setClipChildren(false); f.setClipToPadding(false);
        in.addView(f, new FrameLayout.LayoutParams(dp(5000), dp(3000)));
        in.setClipChildren(false); return f;
    }
    private void place(FrameLayout in, View v, float x, float y, float w, float hh) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(w), dp(hh)); p.leftMargin = dp(x); p.topMargin = dp(y); in.addView(v, p);
    }
    private void style(TextView t, float size, int color, String font) {
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(size)); t.setTextColor(color);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL)); t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }
    private TextView label(FrameLayout in, float x, float y, float w, float size, int color, String font) {
        TextView t = new TextView(this); style(t, size, color, font); place(in, t, x, y, w, size * 1.5f); return t;
    }

    @Override protected void onStart() {
        super.onStart();
        scale = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        try { getContentResolver().registerContentObserver(Shows.URI, true, changes); } catch (RuntimeException ignored) {}
    }
    @Override protected void onStop() {
        super.onStop(); getContentResolver().unregisterContentObserver(changes);
        h.removeCallbacks(turn);
        reset(false);       // ready for the next time Home is pressed, with nothing left to move
        art.rest(current() == null ? null : current().art);         // big pictures are not kept while an app needs the memory
    }
    static volatile boolean front;
    @Override protected void onResume() { super.onResume(); front = true; load(); }
    @Override protected void onPause() { front = false; h.removeCallbacks(turn); super.onPause(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); reset(true); }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { load(); }

    private void reset(boolean animate) {
        h.removeCallbacks(follow); touched = false; col = 0; app = 0; topAt = 0; turns = 0;
        filter = null; fill(); zone = shown.isEmpty() ? APPS : SHOWS; draw(animate);
    }

    // ---- what is on it ----

    private void load() {
        new Thread(() -> { if (Kept.retry(getApplicationContext())) h.post(reread); }).start();     // never holds up the screen
        art.run(() -> {
            List<Shows.Show> s = Shows.read(this);
            StringBuilder k = new StringBuilder(); for (Shows.Show x : s) k.append(x.key()).append(';');
            List<App> a = readApps();
            StringBuilder n = new StringBuilder(); for (App x : a) n.append(x.open.flattenToShortString()).append(';');
            Map<String, Shows.Picks> p = null;
            if (SystemClock.elapsedRealtime() - picksAt > 300_000) { p = Shows.picks(this); picksAt = SystemClock.elapsedRealtime(); }
            Map<String, Shows.Picks> fresh = p;
            h.post(() -> {
                if (fresh != null) {
                    picks = fresh;
                    for (App x : a) {
                        List<Shows.Show> l = Shows.of(s, x.pkg); if (l.isEmpty() && picks.containsKey(x.pkg)) l = picks.get(x.pkg).shows;
                        for (int i = 0; i < Math.min(4, l.size()); i++) art.ahead(l.get(i).art);
                    }
                }
                if (!n.toString().equals(appsKey)) { appsKey = n.toString(); apps = a; buildGrid(); }
                if (!k.toString().equals(showsKey)) { showsKey = k.toString(); all = s; fill(); }
                if (!touched) zone = shown.isEmpty() ? APPS : SHOWS;
                draw(false);
            });
        });
    }

    private List<App> readApps() {
        PackageManager pm = getPackageManager();
        List<App> out = new ArrayList<>(); Set<String> had = new HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String p = r.activityInfo.packageName;
            if (p.equals(getPackageName()) || p.equals(HomeWatch.STOCK_PKG) || !had.add(p)) continue;
            App a = new App(); a.pkg = p; a.name = r.loadLabel(pm).toString(); a.open = new ComponentName(p, r.activityInfo.name); out.add(a);
        }
        out.sort((x, y) -> {
            int i = first.indexOf(x.pkg), j = first.indexOf(y.pkg);
            if (i >= 0 || j >= 0) return Integer.compare(i < 0 ? 99 : i, j < 0 ? 99 : j);
            return x.name.compareToIgnoreCase(y.name);
        });
        return out;
    }

    /** The first row sits in the dock, a little apart from the rest. */
    private static float rowY(int row) { return row == 0 ? 14 : 128 + (row - 1) * 104; }

    private void buildGrid() {
        grid.removeAllViews(); tiles.clear();
        View dock = new View(this); GradientDrawable g = new GradientDrawable(); g.setColor(0x2EFFFFFF); g.setCornerRadius(dp(22)); dock.setBackground(g);
        place(grid, dock, 42, 8, 876, 108);
        for (int i = 0; i < apps.size(); i++) {
            App a = apps.get(i);
            Tile t = new Tile(this, dp(14), dp(14)); t.label = a.name;
            place(grid, t, 46 + (i % COLS) * 174, rowY(i / COLS), 172, 96.75f); tiles.add(t);
            art.run(() -> {
                Bitmap b = banner(a);
                if (b != null) h.post(() -> t.set(b));
            });
        }
        app = Math.min(app, Math.max(0, apps.size() - 1));
    }

    private Bitmap banner(App a) {
        PackageManager pm = getPackageManager();
        try {
            int w = dp(172), hh = dp(96.75f);
            Drawable b = pm.getActivityBanner(a.open);
            if (b == null) b = pm.getApplicationBanner(a.pkg);
            Bitmap out = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(out);
            c.drawColor(0xFF242A36);
            if (b != null) b.setBounds(0, 0, w, hh);
            else { b = pm.getActivityIcon(a.open); int s = hh * 2 / 3; b.setBounds((w - s) / 2, (hh - s) / 2, (w + s) / 2, (hh + s) / 2); }
            b.draw(c); return out;
        } catch (Exception e) { return null; }
    }

    /** Which shows the big picture goes through: one app's when it has any, else everything. */
    private void fill() {
        List<Shows.Show> mine = filter == null ? List.of() : Shows.of(all, filter);
        boolean own = mine.isEmpty() && picks.containsKey(filter);
        if (own) mine = picks.get(filter).shows;
        String name = null; if (!mine.isEmpty()) for (App a : apps) if (a.pkg.equals(filter)) name = a.name;
        shown = mine.isEmpty() ? Shows.everything(all) : mine;
        head = name == null ? "Recently watched" : own ? picks.get(filter).name + "  ·  " + name : "Recently watched on " + name;
        col = Math.min(col, Math.max(0, shown.size() - 1));
    }

    private void followApp() {
        String want = zone == APPS && app < apps.size() ? apps.get(app).pkg : null;
        if (Objects.equals(want, filter)) return;
        String before = ids(shown);
        filter = want; int keep = col;
        List<Shows.Show> next = Shows.of(all, want);
        if (next.isEmpty() && picks.containsKey(want)) next = picks.get(want).shows;
        if (next.isEmpty()) next = Shows.everything(all);
        boolean same = ids(next).equals(before);
        col = same ? keep : 0;
        if (!same) { fill(); turns = 0; }
        draw(true);
    }
    private static String ids(List<Shows.Show> l) { StringBuilder b = new StringBuilder(); for (Shows.Show s : l) b.append(s.id).append(','); return b.toString(); }

    // ---- moving around ----

    private Shows.Show current() { return col < shown.size() ? shown.get(col) : null; }
    private long ms(int real) { return scale <= 0 ? 0 : Math.round(real / scale); }   // the same speed whatever the TV's animation setting

    private void draw(boolean move) {
        for (int i = 0; i < tiles.size(); i++) mark(tiles.get(i), zone == APPS && i == app, 1.05f, move);
        for (int i = 0; i < top.size(); i++) {
            Tile t = top.get(i); float a = zone == TOP ? 1f : 0f;
            mark(t, zone == TOP && i == topAt, 1.04f, move);
            if (!move || scale <= 0) t.setAlpha(a); else t.animate().alpha(a).setDuration(ms(200)).start();
        }
        int row = zone == APPS ? app / COLS : 0;
        slide(grid, 0, row < 2 ? 0 : -dp(rowY(row) - 118), move);
        Shows.Show s = current();
        String k = s == null ? "" : head + s.key();
        if (!k.equals(infoKey)) {
            infoKey = k; info.animate().cancel();
            heading.setText(s == null ? "" : head);
            String n = s == null ? "" : nameOf(s.pkg);
            title.setText(s == null ? "What you watch will show up here" : s.title.isEmpty() ? n : s.title);
            detail.setText(s == null ? "" : s.detail.isEmpty() ? n : n + "  ·  " + s.detail);
            boolean part = s != null && s.length > 0 && s.pos > 0;
            bar.setVisibility(part ? View.VISIBLE : View.INVISIBLE); if (part) { bar.at = s.pos / (float) s.length; bar.invalidate(); }
            play.setText(part ? "Resume" : "Play"); play.setVisibility(s == null ? View.INVISIBLE : View.VISIBLE);
            if (move && scale > 0) { info.setAlpha(0f); info.animate().alpha(1f).setDuration(ms(300)).setInterpolator(ease).start(); } else info.setAlpha(1f);
        }
        boolean on = zone == SHOWS;
        if (play.getTag() == null || (Boolean) play.getTag() != on) {
            play.setTag(on);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(16)); g.setColor(on ? 0xFFFFFFFF : 0x33FFFFFF);
            play.setBackground(g); play.setTextColor(on ? 0xFF0B0E14 : 0xE6FFFFFF);
        }
        dots.set(shown.size(), col);
        Set<String> near = new LinkedHashSet<>();
        if (s != null) for (int i : new int[]{col, col + 1, col - 1}) if (i >= 0 && i < shown.size() && shown.get(i).art != null) {
            near.add(shown.get(i).art);
            if (nameInPicture.contains(shown.get(i).pkg)) art.titled.add(shown.get(i).art);
        }
        art.want(near);
        backdrop(s == null ? null : s.art);
        for (String u : near) if (art.ready(u) == null && (s == null || !u.equals(s.art))) art.load(u, x -> {});
        h.removeCallbacks(turn);
        if (front && zone == APPS && shown.size() > 1) h.postDelayed(turn, 8_000);
    }

    /** While you are on the apps the picture moves on by itself, twice round at most. Never while OK would open what it shows. */
    private void turnPage() {
        if (!front || zone != APPS || shown.size() < 2 || turns >= shown.size() * 2) return;
        turns++; col = (col + 1) % shown.size(); draw(true);
    }

    private String nameOf(String pkg) { for (App a : apps) if (a.pkg.equals(pkg)) return a.name; return ""; }

    private void mark(Tile t, boolean on, float big, boolean move) {
        if (t.on != on) { t.on = on; t.invalidate(); }
        float to = on ? big : REST;
        t.animate().cancel();
        if (!move || scale <= 0) { t.setScaleX(to); t.setScaleY(to); t.setTranslationZ(on ? dp(12) : 0); }
        else if (t.getScaleX() != to) t.animate().scaleX(to).scaleY(to).translationZ(on ? dp(12) : 0).setDuration(ms(260)).setInterpolator(ease).start();
    }
    private void slide(View v, float x, float y, boolean move) {
        v.animate().cancel();
        if (!move || scale <= 0) { v.setTranslationX(x); v.setTranslationY(y); }
        else if (v.getTranslationX() != x || v.getTranslationY() != y) v.animate().translationX(x).translationY(y).setDuration(ms(320)).setInterpolator(ease).start();
    }

    /** Shows a picture behind everything; what was there stays until the new one is ready. */
    private void backdrop(String uri) {
        if (Objects.equals(uri, backKey)) { waiting = null; return; }
        Bitmap b = art.ready(uri);
        if (b == null && uri != null && !uri.isEmpty()) {
            if (uri.equals(waiting)) return;
            waiting = uri;
            art.load(uri, x -> { if (uri.equals(waiting)) { waiting = null; paint(uri, x); } });
            return;
        }
        waiting = null; paint(uri, b);
    }
    private String waiting;

    private void paint(String uri, Bitmap b) {
        backKey = uri;
        // The top one fades over the bottom one; once done only one full-screen picture is left to draw.
        backB.animate().cancel();
        if (backB.getVisibility() == View.VISIBLE) { backA.setImageDrawable(backB.getDrawable()); backA.setAlpha(1f); backA.setVisibility(View.VISIBLE); }
        backB.setImageDrawable(b == null ? new ColorDrawable(0xFF0B0E14) : new BitmapDrawable(getResources(), b));
        backB.setAlpha(0f); backB.setVisibility(View.VISIBLE);
        backB.animate().alpha(1f).setDuration(ms(450)).withEndAction(() -> { backA.setVisibility(View.INVISIBLE); backA.setImageDrawable(null); }).start();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean arrow = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) reset(true); return true; }
        if (!ok && !arrow) return super.dispatchKeyEvent(e);
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        touched = true; turns = 0;
        if (ok) { if (e.getRepeatCount() == 0) press(); return true; }
        int z = zone, c = col, a = app, t = topAt;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) { if (zone == SHOWS && col > 0) col--; else if (zone == APPS && app % COLS > 0) app--; else if (zone == TOP && topAt > 0) topAt--; }
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (zone == SHOWS && col < shown.size() - 1) col++;
            else if (zone == APPS && app % COLS < COLS - 1 && app < apps.size() - 1) app++;
            else if (zone == TOP && topAt < top.size() - 1) topAt++;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (zone == APPS && app >= COLS) app -= COLS;
            else if (zone == APPS) { h.removeCallbacks(follow); followApp(); zone = shown.isEmpty() ? TOP : SHOWS; }
            else if (zone == SHOWS && e.getRepeatCount() == 0) { zone = TOP; topAt = top.size() - 1; }
        }
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (zone == TOP) zone = shown.isEmpty() ? APPS : SHOWS;
            else if (zone == SHOWS && !apps.isEmpty()) {
                zone = APPS; app = 0;
                Shows.Show s = current();      // land on the app the show is from
                if (s != null) for (int i = 0; i < Math.min(COLS, apps.size()); i++) if (apps.get(i).pkg.equals(s.pkg)) app = i;
            } else if (zone == APPS && app / COLS < (apps.size() - 1) / COLS) app = Math.min(app + COLS, apps.size() - 1);
        }
        if (z != zone || c != col || a != app || t != topAt) {
            draw(true);
            if (zone == APPS) { h.removeCallbacks(follow); h.postDelayed(follow, 140); }
        }
        return true;
    }

    private void press() {
        if (zone == TOP) { if (topAt == top.size() - 1) go(new Intent(Settings.ACTION_SETTINGS)); else go(new Intent(INPUTS)); return; }
        if (zone == APPS) { if (app < apps.size()) openApp(apps.get(app).pkg); return; }
        Shows.Show s = current(); if (s == null) return;
        if (s.link != null) try {
            Intent i = Intent.parseUri(s.link, Intent.URI_INTENT_SCHEME);
            // Only ever the app the show belongs to, and never handing on access to anything.
            if (i.getComponent() != null && !s.pkg.equals(i.getComponent().getPackageName())) i.setComponent(null);
            i.setSelector(null); i.setPackage(s.pkg); i.setClipData(null);      // the selector first: setPackage refuses while there is one
            i.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            if (go(i)) return;
        } catch (java.net.URISyntaxException | RuntimeException e) { android.util.Log.w("grannysmithtv", "bad link: " + e); }     // another app wrote it, so it can be anything
        openApp(s.pkg);
    }
    private void openApp(String pkg) {
        for (App a : apps) if (a.pkg.equals(pkg)) { go(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setComponent(a.open)); return; }
    }
    private boolean go(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (RuntimeException e) { android.util.Log.w("grannysmithtv", "could not open: " + e); return false; }
    }
}
