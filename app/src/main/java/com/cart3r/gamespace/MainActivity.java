package com.cart3r.gamespace;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true; // only the bundled page may use the bridge
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    private boolean asking;

    @Override protected void onResume() {
        super.onResume();
        if (asking) return;
        if (!Settings.canDrawOverlays(this)) {
            ask("Izin panel mengambang", "Aktifkan 'Tampil di atas aplikasi lain' untuk RV SPACE.",
                    new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else if (!getSystemService(android.app.NotificationManager.class).isNotificationPolicyAccessGranted()
                && !getPreferences(MODE_PRIVATE).getBoolean("dnd", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("dnd", true).apply();
            ask("Izin senyap notifikasi", "Opsional, supaya game tidak keganggu notifikasi.",
                    new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    private void ask(String title, String message, Intent settings) {
        asking = true;
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("Izinkan", (d, w) -> startActivity(settings))
                .setNegativeButton("Nanti", null)
                .setOnDismissListener(d -> asking = false).show();
    }

    class Bridge {
        @JavascriptInterface public String apps() {
            JSONArray list = new JSONArray();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(getPackageName())) continue;
                try {
                    list.put(new JSONObject().put("pkg", pkg)
                            .put("name", r.loadLabel(getPackageManager()).toString()));
                } catch (Exception ignored) { }
            }
            return list.toString();
        }

        @JavascriptInterface public String icon(String pkg) {
            try {
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.drawable.Drawable d = getPackageManager().getApplicationIcon(pkg);
                d.setBounds(0, 0, 96, 96);
                d.draw(new android.graphics.Canvas(b));
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
                return "data:image/png;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public void exit() { runOnUiThread(() -> finish()); }

        @JavascriptInterface public void launch(String pkg) {
            runOnUiThread(() -> {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    getSharedPreferences("game", MODE_PRIVATE).edit().putString("pkg", pkg).apply();
                    if (Settings.canDrawOverlays(MainActivity.this))
                        startForegroundService(new Intent(MainActivity.this, FloatService.class).putExtra("open", true));
                    startActivity(i);
                }
                else Toast.makeText(MainActivity.this, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show();
            });
        }

        @JavascriptInterface public void floating(boolean on) {
            runOnUiThread(() -> {
                Intent service = new Intent(MainActivity.this, FloatService.class);
                if (!on) { stopService(service); return; }
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "Izinkan 'Tampil di atas aplikasi lain', lalu coba lagi", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    return;
                }
                startForegroundService(service);
            });
        }
    }
}
