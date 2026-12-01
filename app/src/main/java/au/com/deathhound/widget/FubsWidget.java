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

    private static final int RED =
        Color.rgb(255, 35, 45);

    private static final int GREEN =
        Color.rgb(80, 255, 0);

    private static final int YELLOW =
        Color.rgb(255, 220, 0);

    private static final int BLUE =
        Color.rgb(0, 190, 255);

    private static final int GREY =
        Color.rgb(100, 105, 115);

    @Override
    public void onReceive(
        Context context, Intent intent
    ) {
        super.onReceive(context, intent);

        String action = intent.getAction();

        if (action == null) return;

        if (
            action.equals(
                BluetoothAdapter.ACTION_STATE_CHANGED
            ) ||
            action.equals(
                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED
            ) ||
            action.equals(
                WifiManager.WIFI_STATE_CHANGED_ACTION
            ) ||
            action.equals(
                WifiManager.NETWORK_STATE_CHANGED_ACTION
            ) ||
            action.equals(
                ConnectivityManager.CONNECTIVITY_ACTION
            ) ||
            action.equals(
                Intent.ACTION_AIRPLANE_MODE_CHANGED
            ) ||
            action.equals(
                Intent.ACTION_POWER_CONNECTED
            ) ||
            action.equals(
                Intent.ACTION_POWER_DISCONNECTED
            ) ||
            action.equals(
                "au.com.deathhound.widget.REFRESH"
            )
        ) {
            refreshAll(context);
        }
    }

    private void refreshAll(Context context) {

        AppWidgetManager manager =
            AppWidgetManager.getInstance(context);

        int[] ids = manager.getAppWidgetIds(
            new ComponentName(
                context, FubsWidget.class
            )
        );

        onUpdate(context, manager, ids);
    }

    @Override
    public void onUpdate(
        Context context,
        AppWidgetManager manager,
        int[] ids
    ) {
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(
        Context context,
        AppWidgetManager manager,
        int id,
        android.os.Bundle options
    ) {
        updateWidget(context, manager, id);
    }

    private void updateWidget(
        Context context,
        AppWidgetManager manager,
        int id
    ) {
        RemoteViews views = new RemoteViews(
            context.getPackageName(),
            R.layout.fubs_widget
        );

        Bitmap image = renderDashboard(context);

        if (image != null) {
            views.setImageViewBitmap(
                R.id.widget_image, image
            );
        }

        Intent intent = new Intent(
            context, MainActivity.class
        );

        PendingIntent pending =
            PendingIntent.getActivity(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                PendingIntent.FLAG_IMMUTABLE
            );

        views.setOnClickPendingIntent(
            R.id.widget_root, pending
        );

        manager.updateAppWidget(id, views);
    }

    private Bitmap renderDashboard(
        Context context
    ) {

        Bitmap background;

        try (InputStream input =
            context.getAssets().open(
                "fubs_bc_widget.png"
            )) {

            background =
                BitmapFactory.decodeStream(input);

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
            background,
            null,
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

        // BATTERY

        try {
            BatteryManager bm =
                (BatteryManager) context
                    .getSystemService(
                        Context.BATTERY_SERVICE
                    );

            battery = bm.getIntProperty(
                BatteryManager
                    .BATTERY_PROPERTY_CAPACITY
            );

            if (battery < 0 || battery > 100) {
                battery = -1;
            }

        } catch (Exception ignored) {}

        // BLUETOOTH

        try {
            BluetoothAdapter adapter =
                BluetoothAdapter.getDefaultAdapter();

            if (adapter == null ||
                adapter.getState() ==
                    BluetoothAdapter.STATE_OFF) {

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

                bluetoothLight =
                    connected ? GREEN : YELLOW;
            }

        } catch (Exception ignored) {}

        // WIFI SIGNAL

        try {
            WifiManager wm =
                (WifiManager) context
                    .getApplicationContext()
                    .getSystemService(
                        Context.WIFI_SERVICE
                    );

            wifiKnown = true;

            int state = wm.getWifiState();

            wifiOn =
                state == WifiManager.WIFI_STATE_ENABLED;

            if (
                state ==
                WifiManager.WIFI_STATE_DISABLED
            ) {
                wifi = 0;
                wifiLight = RED;

            } else if (wifiOn) {

                WifiInfo info =
                    wm.getConnectionInfo();

                if (info != null) {

                    wifiConnected =
                        info.getSupplicantState() ==
                        SupplicantState.COMPLETED;

                    int rssi = info.getRssi();

                    if (
                        wifiConnected &&
                        rssi > -127 &&
                        rssi < 0
                    ) {
                        wifi =
                            WifiManager
                                .calculateSignalLevel(
                                    rssi, 5
                                );
                    }
                }
            }

        } catch (Exception ignored) {}

        // INTERNET CONNECTION

        try {
            ConnectivityManager cm =
                (ConnectivityManager) context
                    .getSystemService(
                        Context.CONNECTIVITY_SERVICE
                    );

            for (Network network :
                cm.getAllNetworks()) {

                NetworkCapabilities caps =
                    cm.getNetworkCapabilities(
                        network
                    );

                if (caps == null) continue;

                boolean validated =
                    caps.hasCapability(
                        NetworkCapabilities
                            .NET_CAPABILITY_VALIDATED
                    );

                if (caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                )) {

                    wifiConnected = true;
                    wifiInternet |= validated;

                    if (Build.VERSION.SDK_INT >= 29) {

                        Object info =
                            caps.getTransportInfo();

                        if (info instanceof WifiInfo) {

                            int rssi =
                                ((WifiInfo) info)
                                    .getRssi();

                            if (rssi > -127 &&
                                rssi < 0) {

                                wifi =
                                    WifiManager
                                        .calculateSignalLevel(
                                            rssi, 5
                                        );
                            }
                        }
                    }
                }

                if (caps.hasTransport(
                    NetworkCapabilities
                        .TRANSPORT_CELLULAR
                )) {
                    mobileInternet |= validated;
                }
            }

        } catch (Exception ignored) {}

        if (wifiOn) {
            wifiLight =
                wifiConnected && wifiInternet
                    ? GREEN : YELLOW;
        }

        if (wifiLight == RED) {
            wifi = 0;
        }

        // MOBILE SIGNAL

        try {
            TelephonyManager tm =
                (TelephonyManager) context
                    .getSystemService(
                        Context.TELEPHONY_SERVICE
                    );

            if (Build.VERSION.SDK_INT >= 28) {

                SignalStrength signal =
                    tm.getSignalStrength();

                if (signal != null) {
                    mobile = signal.getLevel();
                }
            }

        } catch (Exception ignored) {}

        // MOBILE DATA

        try {
            TelephonyManager tm =
                (TelephonyManager) context
                    .getSystemService(
                        Context.TELEPHONY_SERVICE
                    );

            if (!tm.isDataEnabled()) {

                dataLight = RED;

            } else if (mobileInternet) {

                dataLight = GREEN;

            } else {

                dataLight = YELLOW;
            }

        } catch (Exception ignored) {}

        // TRAFFIC LIGHTS

        drawLight(
            canvas, paint,
            296, 117, bluetoothLight
        );

        drawLight(
            canvas, paint,
            565, 117, wifiLight
        );

        drawLight(
            canvas, paint,
            913, 117, dataLight
        );

        // DISPLAY PANELS

        drawBattery(canvas, paint, battery);

        drawMobile(canvas, paint, mobile);

        drawWifi(
            canvas, paint, wifi,
            wifiOn, wifiKnown,
            wifiConnected, wifiInternet,
            wifiLight
        );

        // UPDATE TIME

        paint.setColor(Color.BLACK);

        canvas.drawRect(
            180, 434, 820, 468, paint
        );

        String time = new SimpleDateFormat(
            "HH:mm", Locale.getDefault()
        ).format(new Date());

        text(canvas, paint,
            "Updated " + time +
            "  •  Tap for controls",
            500, 460, 25, Color.WHITE);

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

    private void drawBattery(
        Canvas c, Paint p, int battery
    ) {
        int colour = battery < 0 ? GREY :
            battery <= 15 ? RED :
            battery <= 30 ? YELLOW :
            GREEN;

        p.setColor(Color.WHITE);

        c.drawRoundRect(
            53, 166, 300, 301,
            20, 20, p
        );

        c.drawRoundRect(
            297, 208, 319, 260,
            6, 6, p
        );

        p.setColor(Color.BLACK);

        c.drawRoundRect(
            63, 176, 290, 291,
            12, 12, p
        );

        p.setColor(colour);

        c.drawRoundRect(
            70, 183, 283, 284,
            9, 9, p
        );

        text(c, p,
            battery < 0 ? "--%" :
            battery + "%",
            176, 261, 76, Color.BLACK);

        text(c, p, "BATTERY",
            176, 348, 43, Color.WHITE);

        text(c, p,
            battery < 0 ? "Unavailable" :
            battery <= 15 ? "LOW POWER!" :
            "Power on, DH",
            176, 392, 29, colour);
    }

    private void drawMobile(
        Canvas c, Paint p, int level
    ) {
        for (int i = 0; i < 4; i++) {

            float x = 407 + i * 48;
            float height = 25 + i * 21;

            p.setColor(
                i < level ?
                    strengthColour(level) : GREY
            );

            c.drawRoundRect(
                x, 247 - height,
                x + 35, 247,
                5, 5, p
            );
        }

        text(c, p,
            level < 0 ? "--/4" :
            level + "/4",
            500, 307, 76, Color.WHITE);

        text(c, p, "MOBILE",
            500, 350, 43, Color.WHITE);

        text(c, p, strengthName(level),
            500, 392, 36,
            strengthColour(level));
    }

    private void drawWifi(
        Canvas c, Paint p,
        int level,
        boolean enabled,
        boolean known,
        boolean connected,
        boolean internet,
        int light
    ) {
        float x = 822;
        float y = 247;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(14);
        p.setStrokeCap(Paint.Cap.ROUND);

        for (int i = 1; i <= 3; i++) {

            float radius = 24 + i * 21;

            p.setColor(
                enabled && level > i
                    ? BLUE : GREY
            );

            c.drawArc(
                x - radius,
                y - radius,
                x + radius,
                y + radius,
                225, 90, false, p
            );
        }

        p.setStyle(Paint.Style.FILL);

        p.setColor(
            enabled && level >= 1
                ? BLUE : GREY
        );

        c.drawCircle(x, y - 6, 10, p);

        text(c, p,
            level < 0 ? "--/4" :
            level + "/4",
            822, 307, 76, Color.WHITE);

        text(c, p, "WI-FI",
            822, 350, 43, Color.WHITE);

        String status;
        int colour;

        if (!known) {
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
                size * 265 /
                p.measureText(value)
            );
        }

        c.drawText(value, x, y, p);
    }
}
