package au.com.deathhound.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.SupplicantState;
import android.os.BatteryManager;
import android.os.Build;
import android.telephony.TelephonyManager;
import android.telephony.SignalStrength;
import android.widget.RemoteViews;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FubsWidget extends AppWidgetProvider {

    private static final int RED = Color.rgb(255,35,45);
    private static final int GREEN = Color.rgb(80,255,0);
    private static final int YELLOW = Color.rgb(255,220,0);
    private static final int BLUE = Color.rgb(0,190,255);
    private static final int GREY = Color.rgb(100,105,115);

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);

        String action = intent.getAction();
        if (action == null) return;

        if (WidgetMonitor.STALE.equals(action)) {
            WidgetMonitor.warn(context, false);
            return;
        }

        if (
            action.equals(BluetoothAdapter.ACTION_STATE_CHANGED) ||
            action.equals(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED) ||
            action.equals(WifiManager.WIFI_STATE_CHANGED_ACTION) ||
            action.equals(WifiManager.NETWORK_STATE_CHANGED_ACTION) ||
            action.equals(ConnectivityManager.CONNECTIVITY_ACTION) ||
            action.equals(Intent.ACTION_AIRPLANE_MODE_CHANGED) ||
            action.equals(Intent.ACTION_POWER_CONNECTED) ||
            action.equals(Intent.ACTION_POWER_DISCONNECTED) ||
            action.equals("au.com.deathhound.widget.REFRESH")
        ) {
            refreshAll(context);
        }
    }

    void refreshAll(Context context) {
        AppWidgetManager manager =
            AppWidgetManager.getInstance(context);

        int[] ids = manager.getAppWidgetIds(
            new ComponentName(context, FubsWidget.class)
        );

        onUpdate(context, manager, ids);
    }

    @Override
    public void onUpdate(
        Context context,
        AppWidgetManager manager,
        int[] ids
    ) {
        int[] all = manager.getAppWidgetIds(
            new ComponentName(context, FubsWidget.class)
        );

        if (all.length == 0) return;

        WidgetMonitor.start(context);

        try {
            RemoteViews views = new RemoteViews(
                context.getPackageName(),
                R.layout.fubs_widget
            );

            Bitmap image = renderDashboard(context);

            if (image == null) {
                WidgetMonitor.warn(context, true);
                return;
            }

            views.setImageViewBitmap(
                R.id.widget_image, image
            );

            views.setViewVisibility(
                R.id.stale,
                android.view.View.GONE
            );

            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    0,
                    new Intent(context, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE
                )
            );

            manager.updateAppWidget(all, views);
            WidgetMonitor.success(context);

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);
            WidgetMonitor.warn(context, true);
        }
    }

    @Override
    public void onDisabled(Context c) {
        WidgetMonitor.stop(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(
        Context c,
        AppWidgetManager m,
        int id,
        android.os.Bundle options
    ) {
        refreshAll(c);
    }

    static int percent(int level, int scale) {
        if (scale <= 0 || level < 0 || level > scale)
            return -1;

        return (int)(100L * level / scale);
    }

    // BATTERY STATUS

    static String charging(
        int battery,
        int plug,
        int status
    ) {
        if (battery == 100)
            return "FULL";

        if (plug < 0)
            return "STATE UNKNOWN";

        if (plug == 0) {
            if (battery < 0)
                return "STATE UNKNOWN";

            return battery <= 15 ? "CRITICAL" :
                   battery <= 30 ? "LOW" :
                   "HEALTHY";
        }

        if (status == BatteryManager.BATTERY_STATUS_CHARGING)
            return "CHARGING";

        if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_DISCHARGING)
            return "NOT CHARGING";

        return "STATE UNKNOWN";
    }

    static float fill(int battery) {
        return 213f * Math.max(
            0, Math.min(100, battery)
        ) / 100f;
    }

    private Bitmap renderDashboard(Context context) {

        Bitmap background;

        try (InputStream input =
            context.getAssets().open("fubs_bc_widget.png")) {

            background = BitmapFactory.decodeStream(input);

        } catch (Exception e) {
            return null;
        }

        if (background == null) return null;

        Bitmap bitmap = Bitmap.createBitmap(
            1000, 500, Bitmap.Config.ARGB_8888
        );

        Canvas canvas = new Canvas(bitmap);

        Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG |
            Paint.FILTER_BITMAP_FLAG
        );

        canvas.drawBitmap(
            background, null,
            new Rect(0, 0, 1000, 500),
            paint
        );

        background.recycle();

        int battery = -1;
        int mobile = -1;
        int wifi = -1;

        int bluetoothLight = YELLOW;
        int wifiLight = YELLOW;
        int dataLight = YELLOW;

        boolean wifiOn = false;
        boolean wifiKnown = false;
        boolean wifiConnected = false;
        boolean wifiInternet = false;
        boolean mobileInternet = false;

        String charge = "STATE UNKNOWN";
        String btIssue = null;
        String mobileIssue = null;
        String wifiIssue = null;

        // BATTERY INFORMATION

        try {
            Intent b = context.registerReceiver(
                null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            );

            if (b != null) {
                battery = percent(
                    b.getIntExtra(
                        BatteryManager.EXTRA_LEVEL, -1
                    ),
                    b.getIntExtra(
                        BatteryManager.EXTRA_SCALE, -1
                    )
                );

                charge = charging(
                    battery,
                    b.getIntExtra(
                        BatteryManager.EXTRA_PLUGGED, -1
                    ),
                    b.getIntExtra(
                        BatteryManager.EXTRA_STATUS, -1
                    )
                );
            }

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);
        }

        // BLUETOOTH

        try {
            BluetoothAdapter adapter =
                BluetoothAdapter.getDefaultAdapter();

            if (adapter == null) {
                btIssue = "BT UNSUPPORTED";

            } else if (
                Build.VERSION.SDK_INT >= 31 &&
                context.checkSelfPermission(
                    android.Manifest.permission.BLUETOOTH_CONNECT
                ) != 0
            ) {
                btIssue = "BT NO PERMISSION";

            } else if (
                adapter.getState() == BluetoothAdapter.STATE_OFF
            ) {
                bluetoothLight = RED;

            } else if (adapter.isEnabled()) {

                boolean connected =
                    adapter.getProfileConnectionState(
                        BluetoothProfile.HEADSET
                    ) == BluetoothProfile.STATE_CONNECTED

                    || adapter.getProfileConnectionState(
                        BluetoothProfile.A2DP
                    ) == BluetoothProfile.STATE_CONNECTED

                    || adapter.getProfileConnectionState(
                        BluetoothProfile.GATT
                    ) == BluetoothProfile.STATE_CONNECTED;

                bluetoothLight = connected ? GREEN : YELLOW;
            }

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);

            btIssue = "BT " +
                (e instanceof SecurityException
                ? "NO PERMISSION" : "UNAVAILABLE");
        }

        // WIFI SIGNAL

        try {
            WifiManager wm = (WifiManager)
                context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);

            if (wm == null)
                wifiIssue = "UNSUPPORTED";

            wifiKnown = wm != null;

            int state = wm.getWifiState();

            if (state == WifiManager.WIFI_STATE_UNKNOWN)
                wifiIssue = "UNKNOWN";

            wifiOn = state == WifiManager.WIFI_STATE_ENABLED;

            if (state == WifiManager.WIFI_STATE_DISABLED) {

                wifi = 0;
                wifiLight = RED;

            } else if (wifiOn) {

                WifiInfo info = wm.getConnectionInfo();

                if (info != null) {

                    wifiConnected =
                        info.getSupplicantState() ==
                        SupplicantState.COMPLETED;

                    int rssi = info.getRssi();

                    if (wifiConnected &&
                        rssi > -127 && rssi < 0) {

                        wifi = WifiManager.calculateSignalLevel(
                            rssi, 5
                        );
                    }
                }
            }

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);

            if (wifiIssue == null)
                wifiIssue =
                    (e instanceof SecurityException
                    ? "NO PERMISSION" : "UNAVAILABLE");
        }

        // INTERNET CONNECTION

        try {
            ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(
                    Context.CONNECTIVITY_SERVICE
                );

            for (Network network : cm.getAllNetworks()) {

                NetworkCapabilities caps =
                    cm.getNetworkCapabilities(network);

                if (caps == null) continue;

                boolean validated = caps.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                );

                if (caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI)) {

                    wifiConnected = true;
                    wifiInternet |= validated;

                    if (Build.VERSION.SDK_INT >= 29) {

                        Object info = caps.getTransportInfo();

                        if (info instanceof WifiInfo) {

                            int rssi = ((WifiInfo) info).getRssi();

                            if (rssi > -127 && rssi < 0) {

                                wifi = WifiManager.calculateSignalLevel(
                                    rssi, 5
                                );
                            }
                        }
                    }
                }

                if (caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_CELLULAR)) {

                    mobileInternet |= validated;
                }
            }

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);

            wifiIssue =
                (e instanceof SecurityException
                ? "NO PERMISSION" : "UNAVAILABLE");
        }

        if (wifiOn) {
            wifiLight = wifiConnected && wifiInternet
                ? GREEN : YELLOW;
        }

        if (wifiLight == RED) {
            wifi = 0;
        }

        // MOBILE SIGNAL

        try {
            TelephonyManager tm =
                context.getSystemService(TelephonyManager.class);

            if (android.provider.Settings.Global.getInt(
                    context.getContentResolver(),
                    android.provider.Settings.Global.AIRPLANE_MODE_ON,
                    0
                ) != 0) {

                mobileIssue = "AIRPLANE MODE";

            } else if (
                tm == null ||
                !context.getPackageManager().hasSystemFeature(
                    "android.hardware.telephony"
                )
            ) {
                mobileIssue = "UNSUPPORTED";

            } else if (
                context.checkSelfPermission(
                    android.Manifest.permission.READ_PHONE_STATE
                ) != 0
            ) {
                mobileIssue = "NO PERMISSION";

            } else if (
                tm.getSimState() ==
                TelephonyManager.SIM_STATE_ABSENT
            ) {
                mobileIssue = "NO SIM";

            } else if (
                tm.getSimState() !=
                TelephonyManager.SIM_STATE_READY
            ) {
                mobileIssue = "SIM NOT READY";

            } else {

                dataLight = !tm.isDataEnabled()
                    ? RED : mobileInternet ? GREEN : YELLOW;

                if (Build.VERSION.SDK_INT < 28) {

                    mobileIssue = "UNSUPPORTED";

                } else {

                    SignalStrength signal =
                        tm.getSignalStrength();

                    if (signal != null)
                        mobile = signal.getLevel();
                    else
                        mobileIssue = "UNAVAILABLE";
                }
            }

        } catch (RuntimeException e) {
            WidgetMonitor.log(e);

            mobileIssue = e instanceof SecurityException
                ? "NO PERMISSION" : "UNAVAILABLE";
        }

        if (btIssue != null)
            bluetoothLight = GREY;

        if (mobileIssue != null)
            dataLight = GREY;

        if (wifiIssue != null) {
            wifi = -1;
            wifiLight = GREY;
        }

        // TRAFFIC LIGHT POSITIONS
        // BLUETOOTH | MOBILE DATA | WI-FI

        drawLight(canvas, paint, 296, 117, bluetoothLight);
        drawLight(canvas, paint, 617, 117, dataLight);
        drawLight(canvas, paint, 913, 117, wifiLight);

        // DISPLAY PANELS

        drawBattery(canvas, paint, battery, charge);

        drawMobile(canvas, paint, mobile, mobileIssue);

        drawWifi(
            canvas, paint, wifi,
            wifiOn, wifiKnown,
            wifiConnected, wifiInternet,
            wifiLight, wifiIssue
        );

        // UPDATE TIME

        paint.setColor(Color.BLACK);

        canvas.drawRect(
            45, 426, 955, 473, paint
        );

        String time = new SimpleDateFormat(
            "HH:mm", Locale.getDefault()
        ).format(new Date());

        text(canvas, paint,
            "Updated " + time + "  •  " +
            (btIssue == null ? "Tap for controls" : btIssue),
            500, 461, 36, Color.WHITE);

        return bitmap;
    }

    private void drawLight(
        Canvas c, Paint p,
        float x, float y, int colour
    ) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.BLACK);

        c.drawCircle(x, y, 15, p);

        p.setColor(colour);
        p.setShadowLayer(8, 0, 0, colour);

        c.drawCircle(x, y, 12, p);

        p.clearShadowLayer();

        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);

        c.drawCircle(x, y, 12, p);

        p.setStyle(Paint.Style.FILL);
    }

    // UPDATED BATTERY PANEL

    private void drawBattery(
        Canvas c, Paint p, int battery, String charge
    ) {
        int colour = battery < 0 ? GREY :
            battery <= 15 ? RED :
            battery <= 30 ? YELLOW : GREEN;

        p.setColor(Color.WHITE);

        c.drawRoundRect(
            53, 166, 300, 301, 20, 20, p
        );

        c.drawRoundRect(
            297, 208, 319, 260, 6, 6, p
        );

        p.setColor(Color.BLACK);

        c.drawRoundRect(
            63, 176, 290, 291, 12, 12, p
        );

        p.setColor(colour);

        if (battery > 0) {
            c.save();

            c.clipRect(
                70f, 183f,
                70f + fill(battery), 284f
            );

            c.drawRoundRect(
                70, 183, 283, 284, 9, 9, p
            );

            c.restore();
        }

        String label = battery < 0
            ? "--%" : battery + "%";

        p.setShadowLayer(5, 0, 0, Color.BLACK);

        text(c, p, label,
            176, 261, 76, Color.WHITE);

        p.clearShadowLayer();

        text(c, p, "BATTERY",
            176, 348, 43, Color.WHITE);

        int statusColour =
            "CHARGING".equals(charge) ? BLUE :
            "STATE UNKNOWN".equals(charge) ? GREY :
            "NOT CHARGING".equals(charge) ? YELLOW :
            colour;

        text(c, p, charge,
            176, 392, 38, statusColour);
    }

    private void drawMobile(
        Canvas c, Paint p, int level, String issue
    ) {
        for (int i = 0; i < 4; i++) {

            float x = 407 + i * 48;
            float height = 25 + i * 21;

            p.setColor(
                i < level ? strengthColour(level) : GREY
            );

            c.drawRoundRect(
                x, 247 - height,
                x + 35, 247, 5, 5, p
            );
        }

        text(c, p,
            level < 0 ? "--/4" : level + "/4",
            500, 307, 76, Color.WHITE);

        text(c, p, "MOBILE",
            500, 350, 43, Color.WHITE);

        text(c, p,
            issue == null ? strengthName(level) : issue,
            500, 392, 36,
            issue == null ? strengthColour(level) : Color.WHITE);
    }

    private void drawWifi(
        Canvas c, Paint p,
        int level,
        boolean enabled,
        boolean known,
        boolean connected,
        boolean internet,
        int light, String issue
    ) {
        float x = 822;
        float y = 247;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(14);
        p.setStrokeCap(Paint.Cap.ROUND);

        for (int i = 1; i <= 3; i++) {

            float radius = 24 + i * 21;

            p.setColor(
                enabled && level > i ? BLUE : GREY
            );

            c.drawArc(
                x - radius, y - radius,
                x + radius, y + radius,
                225, 90, false, p
            );
        }

        p.setStyle(Paint.Style.FILL);

        p.setColor(
            enabled && level >= 1 ? BLUE : GREY
        );

        c.drawCircle(x, y - 6, 10, p);

        text(c, p,
            level < 0 ? "--/4" : level + "/4",
            822, 307, 76, Color.WHITE);

        text(c, p, "WI-FI",
            822, 350, 43, Color.WHITE);

        String status;
        int colour;

        if (issue != null) {

            status = issue;
            colour = Color.WHITE;

        } else if (!known) {

            status = "Unavailable";
            colour = YELLOW;

        } else if (light == RED) {

            status = "OFF";
            colour = RED;

        } else if (!enabled) {

            status = "Changing...";
            colour = YELLOW;

        } else if (!connected) {

            status = "Disconnected";
            colour = YELLOW;

        } else if (!internet) {

            status = "No internet";
            colour = YELLOW;

        } else {

            status = strengthName(level);
            colour = BLUE;
        }

        text(c, p, status,
            822, 392, 32, colour);
    }

    private String strengthName(int level) {
        switch (level) {
            case 0: return "No signal";
            case 1: return "Weak";
            case 2: return "Fair";
            case 3: return "Good";
            case 4: return "Excellent";
            default: return "Unavailable";
        }
    }

    private int strengthColour(int level) {
        if (level < 0) return GREY;
        if (level <= 1) return RED;
        if (level == 2) return YELLOW;
        return GREEN;
    }

    private void text(
        Canvas c, Paint p,
        String value,
        float x, float y,
        float size, int colour
    ) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(colour);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.CENTER);

        p.setTypeface(
            Typeface.create(
                "sans-serif-condensed",
                Typeface.BOLD
            )
        );

        if (y > 150 && y < 430 &&
            p.measureText(value) > 265) {

            p.setTextSize(
                size * 265 / p.measureText(value)
            );
        }

        c.drawText(value, x, y, p);
    }
}