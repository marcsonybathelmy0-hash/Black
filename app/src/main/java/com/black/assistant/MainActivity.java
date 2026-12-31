package com.black.assistant;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    private TextView screen;
    private SharedPreferences prefs;
    private boolean asked, overlayAsked;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("black", MODE_PRIVATE);
        screen = new TextView(this);
        screen.setTextSize(22);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(40, 40, 40, 40);
        screen.setOnClickListener(v -> start());
        screen.setOnLongClickListener(v -> { askKey(); return true; });
        setContentView(screen);
    }

    @Override protected void onResume() {
        super.onResume();
        start();
    }

    private void askKey() {
        if (dialog != null && dialog.isShowing()) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        dialog = new AlertDialog.Builder(this)
                .setTitle("Kole kle Gemini ou a")
                .setView(input)
                .setPositiveButton("OK", (d, w) -> {
                    prefs.edit().putString("key",
                            input.getText().toString().trim()).apply();
                    screen.post(this::start);
                }).show();
    }

    private void start() {
        if (prefs.getString("key", "").isEmpty()) { askKey(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            if (!asked) {
                asked = true;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            } else screen.setText("Bay pèmisyon mikro a nan Paramètres.");
            return;
        }
        startForegroundService(new Intent(this, KeepService.class));
        screen.setText("Black ap koute. Ou ka soti nan aplikasyon an.");
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        if (!Settings.canDrawOverlays(this) && !overlayAsked) {
            overlayAsked = true;
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
    }
}
