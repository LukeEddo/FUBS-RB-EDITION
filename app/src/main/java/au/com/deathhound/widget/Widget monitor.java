package au.com.deathhound.widget;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.telephony.*;
import android.widget.RemoteViews;
import android.util.Log;

// Application context only. Android may reclaim this process at any time.
final class WidgetMonitor extends BroadcastReceiver {
    static final String STALE = "au.com.deathhound.widget.STALE";
    static final long LIMIT = 30 * 60_000L;
    private static WidgetMonitor active;
    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh;
    private PhoneStateListener phone;
    private boolean registered, watching;
    private long next;
    private boolean pending;
    private final ConnectivityManager.NetworkCallback network =
        new ConnectivityManager.NetworkCallback() {
            public void onAvailable(Network n) { changed(); }
            public void onLost(Network n) { changed(); }
            public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { changed(); }
        };

    private WidgetMonitor(Context context) {
        app = context.getApplicationContext();
        refresh = () -> {
            if (active != this) return;
            pending = false;
            next = SystemClock.uptimeMillis() + 5000;
            new FubsWidget().refreshAll(app);
        };
    }

    private void changed() {
        handler.post(() -> {
            if (active == this && !pending)
                { pending = true; handler.postAtTime(refresh, Math.max(next, SystemClock.uptimeMillis()+400)); }
        });
    }

    public void onReceive(Context c, Intent i) {
        if (isInitialStickyBroadcast()) return;
        String action = i.getAction();
        if (Intent.ACTION_POWER_CONNECTED.equals(action) ||
            Intent.ACTION_POWER_DISCONNECTED.equals(action) ||
            Intent.ACTION_AIRPLANE_MODE_CHANGED.equals(action)) {
            handler.removeCallbacks(refresh);
            handler.postDelayed(refresh, 150);
        } else changed();
    }

    static void start(Context c) {
        if (active == null) {
            active = new WidgetMonitor(c);
            active.attach();
        }
        active.listen();
    }

    private void attach() {
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        for (String a : new String[]{Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_AIRPLANE_MODE_CHANGED,
            Intent.ACTION_SCREEN_ON, WifiManager.RSSI_CHANGED_ACTION,
            WifiManager.WIFI_STATE_CHANGED_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION,
            android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED,
            android.bluetooth.BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED}) f.addAction(a);
        // System broadcasts only. Read state from services, never from sender extras.
        try {
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(this, f, Context.RECEIVER_EXPORTED);
            else app.registerReceiver(this, f);
            registered = true;
        } catch (RuntimeException e) { log(e); }
        try {
            app.getSystemService(ConnectivityManager.class).registerNetworkCallback(
                new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).build(), network);
            watching = true;
        } catch (RuntimeException e) { log(e); }
    }

    private void listen() {
        if (phone != null || app.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) != 0) return;
        try {
            PhoneStateListener listener = new PhoneStateListener() {
                public void onSignalStrengthsChanged(SignalStrength s) { changed(); }
                public void onServiceStateChanged(ServiceState s) { changed(); }
                public void onDataConnectionStateChanged(int state) { changed(); }
            };
            app.getSystemService(TelephonyManager.class).listen(listener,
                PhoneStateListener.LISTEN_SIGNAL_STRENGTHS | PhoneStateListener.LISTEN_SERVICE_STATE |
                PhoneStateListener.LISTEN_DATA_CONNECTION_STATE);
            phone = listener;
        } catch (RuntimeException e) { log(e); }
    }

    static void stop(Context c) {
        c.getSystemService(AlarmManager.class).cancel(timer(c));
        WidgetMonitor m = active;
        active = null;
        if (m == null) return;
        m.handler.removeCallbacksAndMessages(null);
        if (m.registered) m.app.unregisterReceiver(m);
        try {
            if (m.watching) m.app.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(m.network);
        } catch (RuntimeException e) { log(e); }
        try {
            if (m.phone != null) m.app.getSystemService(TelephonyManager.class).listen(m.phone, 0);
        } catch (RuntimeException e) { log(e); }
    }

    private static PendingIntent timer(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, FubsWidget.class).setAction(STALE),
            PendingIntent.FLAG_IMMUTABLE);
    }

    static void success(Context c) {
        long now = SystemClock.elapsedRealtime();
        c.getSharedPreferences("freshness", 0).edit().putLong("last", now).apply();
        c.getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME, now + LIMIT, timer(c));
    }

    static void warn(Context c, boolean failed) {
        long age = SystemClock.elapsedRealtime() - c.getSharedPreferences("freshness", 0).getLong("last", -LIMIT);
        if (!failed && age >= 0 && age < LIMIT) return;
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, FubsWidget.class));
        if (ids.length == 0) return;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.fubs_widget);
        v.setViewVisibility(R.id.stale, android.view.View.VISIBLE);
        m.partiallyUpdateAppWidget(ids, v);
    }

    static void log(RuntimeException e) { Log.w("FUBS", "Widget state unavailable", e); }
}
