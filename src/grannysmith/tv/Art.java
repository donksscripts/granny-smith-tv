package grannysmith.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Pictures at the exact size they are drawn, decoded off the screen's thread and kept on disk. */
final class Art {
    static final String AGENT = "granny-smith-tv/0.1";
    private final Context c;
    private final int w, h; private final float d;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> mem = new LruCache<>(4);      // full-screen ones, about 8 MB each
    private final ExecutorService one = Executors.newSingleThreadExecutor();      // decoded one at a time, for the memory
    private volatile java.util.Set<String> wanted = java.util.Set.of();

    Art(Context c, int w, int h, float d) { this.d = d; this.c = c.getApplicationContext(); this.w = w; this.h = h; }

    /** The one on screen and its neighbours. Anything else still waiting is dropped. */
    /** Pictures with the show's name printed in them. Shown whole, clear of our own words and the apps. */
    final java.util.Set<String> titled = ConcurrentHashMap.newKeySet();
    void want(java.util.Set<String> uris) { wanted = uris; }
    /** While an app is in front only the picture Home opens with is kept. */
    void rest(String uri) {
        wanted = uri == null ? java.util.Set.of() : java.util.Set.of(uri);
        for (String k : mem.snapshot().keySet()) if (!k.equals(uri)) mem.remove(k);
    }

    Bitmap ready(String uri) { return uri == null ? null : mem.get(uri); }

    /** Hands back null when there is no picture to be had. */
    void load(String uri, Consumer<Bitmap> done) {
        if (uri == null || uri.isEmpty()) return;
        one.execute(() -> {
            Bitmap b = mem.get(uri);
            if (b == null) {
                if (!wanted.contains(uri)) return;
                try { b = fit(decode(uri), titled.contains(uri)); mem.put(uri, b); }
                catch (Exception | OutOfMemoryError e) { android.util.Log.w("grannysmithtv", "no picture: " + e); }
            }
            Bitmap r = b;
            main.post(() -> done.accept(r));
        });
    }

    private final ExecutorService quiet = Executors.newSingleThreadExecutor();
    /** Fetches a picture ahead of time, one at a time, without decoding it. */
    void ahead(String uri) { if (uri != null && uri.startsWith("http")) quiet.execute(() -> { try { file(uri); } catch (IOException ignored) {} }); }

    private File file(String uri) throws IOException {
            File f = new File(c.getCacheDir(), Integer.toHexString(uri.hashCode()) + "_" + uri.length());
            if (!f.exists()) {
                String u = uri.replaceFirst("^http://", "https://");
                try { fetch(u, f); }
                catch (FileNotFoundException e) {       // not every video has YouTube's larger size
                    if (!u.contains("/sddefault.")) throw e;
                    fetch(u.replace("/sddefault.", "/hqdefault."), f);
                }
            }
            f.setLastModified(System.currentTimeMillis());
            return f;
    }

    private Bitmap decode(String uri) throws IOException {
        ImageDecoder.Source src;
        if (uri.startsWith("http")) {
            src = ImageDecoder.createSource(file(uri));
        } else src = ImageDecoder.createSource(c.getContentResolver(), Uri.parse(uri));
        return ImageDecoder.decodeBitmap(src, (dec, info, s) -> {
            dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int iw = info.getSize().getWidth(), ih = info.getSize().getHeight();
            float k = iw < ih * 1.25f ? 236 * this.d / ih : Math.max(w / (float) iw, h / (float) ih);
            if (k < 1) dec.setTargetSize(Math.max(1, Math.round(iw * k)), Math.max(1, Math.round(ih * k)));
        });
    }

    private void fetch(String uri, File f) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(uri).openConnection();
        u.setConnectTimeout(8000); u.setReadTimeout(12000); u.setRequestProperty("User-Agent", AGENT);
        File t = File.createTempFile("art", null, c.getCacheDir());
        try (InputStream in = u.getInputStream(); OutputStream o = new FileOutputStream(t)) {
            byte[] buf = new byte[32768]; long n = 0;
            for (int r; (r = in.read(buf)) > 0; ) { o.write(buf, 0, r); if ((n += r) > 15_000_000) throw new IOException("too big"); }
            if (!t.renameTo(f)) throw new IOException("not saved");
        } finally { u.disconnect(); t.delete(); }
    }

    private static final int DARK = 0x0B0E14;

    /** The whole screen in one picture, shading included, so there is a single layer to draw.
     *  A large wide picture fills the screen. The others sit top right over a blurred copy. */
    private Bitmap fit(Bitmap s, boolean titled) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        boolean tall = s.getWidth() < s.getHeight() * 1.25f, full = !tall && !titled && s.getWidth() >= w * .5f;
        if (full) {
            float k = Math.max(w / (float) s.getWidth(), h / (float) s.getHeight()), dw = s.getWidth() * k;
            cv.drawBitmap(s, null, new RectF((w - dw) / 2, 0, (w + dw) / 2, s.getHeight() * k), p);
        } else {
            Bitmap soft = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(s, 48, Math.max(1, 48 * s.getHeight() / s.getWidth()), true), 12, 7, true);
            cv.drawBitmap(Bitmap.createScaledBitmap(soft, 192, 108, true), null, new RectF(0, 0, w, h), p);
            cv.drawColor(0x66000000 | DARK);
            beside(cv, s, tall, titled, p);
        }
        shade(cv, 0, 0, 0, h * .16f, 0x80, 0);                       // the clock
        shade(cv, 0, 0, w * .62f, 0, full ? 0xB4 : 0x70, 0);         // the words
        shade(cv, 0, h * (full ? .30f : .52f), 0, h * .64f, 0, 0xB8);                // the apps
        s.recycle(); out.setHasAlpha(false);
        Bitmap hw = out.copy(Bitmap.Config.HARDWARE, false);
        if (hw != null) { out.recycle(); return hw; }
        return out;
    }

    /** From one strength of dark to another, along a line. */
    private void shade(Canvas cv, float x0, float y0, float x1, float y1, int from, int to) {
        Paint p = new Paint(Paint.DITHER_FLAG);
        boolean down = x1 == 0;
        p.setShader(new LinearGradient(0, down ? y0 : 0, down ? 0 : x1, down ? y1 : 0, from << 24 | DARK, to << 24 | DARK, Shader.TileMode.CLAMP));
        cv.drawRect(0, down ? y0 : 0, down ? w : x1, down && to == 0 ? y1 : h, p);
    }

    private void beside(Canvas cv, Bitmap s, boolean tall, boolean titled, Paint p) {
        float hh = tall ? 236 * d : 340 * d, ww = hh * s.getWidth() / s.getHeight(), x = tall ? w - 48 * d - ww : w - ww, y = tall ? 54 * d : 0;
        RectF at = new RectF(x, y, x + ww, y + hh);
        if (tall) {
            Path r = new Path(); r.addRoundRect(at, 12 * d, 12 * d, Path.Direction.CW);
            cv.save(); cv.clipPath(r); cv.drawBitmap(s, null, at, p); cv.restore(); return;
        }
        int l = cv.saveLayer(at, null);
        int in = titled ? Math.round(s.getWidth() * .015f) : 0;      // some of these come with a thin pale border
        cv.drawBitmap(s, new Rect(in, in, s.getWidth() - in, s.getHeight() - in), at, p);
        Paint m = new Paint(); m.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        m.setShader(new LinearGradient(x, 0, x + ww * .18f, 0, 0, 0xFF000000, Shader.TileMode.CLAMP)); cv.drawRect(at, m);
        m.setShader(new LinearGradient(0, y + hh * .8f, 0, y + hh, 0xFF000000, 0, Shader.TileMode.CLAMP)); cv.drawRect(at, m);
        cv.restoreToCount(l);
    }

    void tidy() {
        pool.execute(() -> {
            File[] fs = c.getCacheDir().listFiles();
            if (fs == null || fs.length < 200) return;
            java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = 150; i < fs.length; i++) fs[i].delete();
        });
    }
    void run(Runnable r) { pool.execute(r); }
}
