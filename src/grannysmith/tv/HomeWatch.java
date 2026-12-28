package grannysmith.tv;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

/** Google's home stays switched on (the Assistant needs it); when its home screen comes up, ours opens over it. */
public class HomeWatch extends AccessibilityService {
    static final String STOCK_PKG = "com.google.android.apps.tv.launcherx";
    static final String STOCK_HOME = STOCK_PKG + ".home.HomeActivity";
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean stockInFront, google;
    private long last = -10_000, assistant = -1_000_000, homeKey = -10_000;
    private static final String ASSISTANT = "com.google.android.katniss";
    /** Android tells apps when the Home button itself is pressed. */
    private final BroadcastReceiver key = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!"homekey".equals(i.getStringExtra("reason"))) return;

            homeKey = SystemClock.elapsedRealtime(); assistant = -1_000_000;
            // The press itself is never held back: the Assistant's panel only closes when it hears it.
            // Coming forward at once means Google's home is covered before it has drawn. The later looks are for
            // when it still lands on top, as it does from the Assistant's results.
            h.postDelayed(HomeWatch.this::open, 40);
            for (int t : new int[]{300, 900}) h.postDelayed(() -> { if (google && !MainActivity.front) open(); }, t);
        }
    };

    @Override protected void onServiceConnected() {
        IntentFilter home = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(key, home, Context.RECEIVER_NOT_EXPORTED);     // Android 14 insists on being told; Android itself still gets through
        else registerReceiver(key, home);
        if (SystemClock.elapsedRealtime() < 90_000) open();   // the TV has just started
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        long now = SystemClock.elapsedRealtime();
        String cls = String.valueOf(e.getClassName());
        google = STOCK_PKG.contentEquals(e.getPackageName());
        // Right after Home is pressed its first window can come without the screen's name.
        stockInFront = google && (STOCK_HOME.equals(cls) || now - homeKey < 2_000);
        if (google && cls.endsWith("GatewayActivity")) assistant = now;      // the way into the Assistant's results

        if (ASSISTANT.contentEquals(e.getPackageName())) assistant = now;
        if (!stockInFront) return;
        // The Assistant shows what it found inside Google's home. Leave that up unless Home was pressed.
        if (now - assistant < 60_000 && now - homeKey > 2_000) return;
        long wait = 700 - (SystemClock.elapsedRealtime() - last);
        if (wait <= 0) open();
        else h.postDelayed(() -> { if (stockInFront && !MainActivity.front) open(); }, wait);
    }

    private void open() {
        last = SystemClock.elapsedRealtime();
        startActivity(new Intent(this, MainActivity.class).putExtra("home", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    @Override public boolean onUnbind(Intent i) { h.removeCallbacksAndMessages(null); try { unregisterReceiver(key); } catch (RuntimeException ignored) {} return super.onUnbind(i); }
    @Override public void onInterrupt() {}
}
