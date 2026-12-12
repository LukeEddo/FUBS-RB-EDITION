package au.com.deathhound.widget;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(24, 24, 24, 24);
        root.setBackgroundColor(Color.BLACK);

        TextView title = new TextView(this);
        title.setText("FUBS BC EDITION");
        title.setTextColor(Color.RED);
        title.setTextSize(30);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(
            "BIGGER NUMBERS.\nLESS SQUINTING."
        );
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(20);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);

        addButton(root, "GRANT PERMISSIONS", () -> {
            if (Build.VERSION.SDK_INT >= 31) {
                requestPermissions(new String[]{
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.BLUETOOTH_CONNECT
                }, 100);
            } else {
                requestPermissions(new String[]{
                    Manifest.permission.READ_PHONE_STATE
                }, 100);
            }
        });

        addButton(root, "REFRESH WIDGET", () -> {
            refreshWidget();
            Toast.makeText(this,
                "Refresh requested",
                Toast.LENGTH_SHORT).show();
        });

        addButton(root, "WI-FI SETTINGS", () ->
            startActivity(new Intent(
                Settings.ACTION_WIFI_SETTINGS)));

        addButton(root, "BLUETOOTH SETTINGS", () ->
            startActivity(new Intent(
                Settings.ACTION_BLUETOOTH_SETTINGS)));

        addButton(root, "MOBILE DATA SETTINGS", () ->
            startActivity(new Intent(
                Settings.ACTION_WIRELESS_SETTINGS)));

        addButton(root, "CLOSE", () -> finish());

        TextView footer = new TextView(this);
        footer.setText(
            "DEATHHOUND INDUSTRIES\n" +
            "Powered by caffeine and stubbornness."
        );
        footer.setTextColor(Color.LTGRAY);
        footer.setGravity(Gravity.CENTER);
        footer.setTextSize(14);
        root.addView(footer);

        setContentView(root);
    }

    private void addButton(
        LinearLayout root,
        String text,
        Runnable action
    ) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(18);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(
            android.content.res.ColorStateList
                .valueOf(Color.rgb(150, 0, 0))
        );

        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(
                -1, -2
            );

        params.setMargins(0, 12, 0, 12);
        button.setLayoutParams(params);
        button.setOnClickListener(v -> action.run());
        root.addView(button);
    }

    private void refreshWidget() {
        AppWidgetManager manager =
            AppWidgetManager.getInstance(this);

        ComponentName provider =
            new ComponentName(this, FubsWidget.class);

        int[] ids = manager.getAppWidgetIds(provider);

        Intent intent = new Intent(
            this, FubsWidget.class
        );

        intent.setAction(
            AppWidgetManager.ACTION_APPWIDGET_UPDATE
        );

        intent.putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_IDS, ids
        );

        sendBroadcast(intent);
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] grantResults
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        );

        if (requestCode != 100) return;
        boolean denied = grantResults.length == 0;
        for (int result : grantResults)
            denied |= result != android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (denied) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Permission missing")
                .setMessage("Phone allows mobile readings. Nearby devices allows Bluetooth status. Missing readings show NO PERMISSION. You can enable access in App settings → Permissions.")
                .setPositiveButton("APP SETTINGS", (dialog, which) ->
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("CLOSE", null).show();
        }
        refreshWidget();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshWidget();
    }
}
