package com.cart3r.gamespace;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;

public class FloatService extends Service {
    private static final int ACCENT = 0xffe0361c;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] colors = {0xffff1f1f, 0xffc0ea68, 0xff00eaff, 0xff00ff66, 0xffffe500, 0xffffffff};
    private SharedPreferences prefs;
    private View dialog;
    private float dp;
    private WindowManager wm;
    private View bubble, cross;
    private FrameLayout panel;
    private TextView info;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (panel == null) return;
            ActivityManager.MemoryInfo mem = memory();
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            String battery = "";
            if (b != null) battery = "\nBaterai " + b.getIntExtra("level", 0) * 100 / Math.max(1, b.getIntExtra("scale", 100))
                    + "%  " + b.getIntExtra("temperature", 0) / 10 + "°C";
            info.setText(new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date())
                    + "\nRAM bebas " + mem.availMem / 1048576 + " MB" + battery);
            main.postDelayed(this, 2000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && intent.getBooleanExtra("open", false) && wm != null)
            main.postDelayed(this::openPanel, 2500);
        return START_NOT_STICKY;
    }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("float", "Panel mengambang", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "float")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("RV SPACE aktif").build());
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        dp = getResources().getDisplayMetrics().density;
        wm = getSystemService(WindowManager.class);
        prefs = getSharedPreferences("cross", MODE_PRIVATE);
        addBubble();
        heat.run();
    }

    private WindowManager.LayoutParams params(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | flags, PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = 1;
        return p;
    }

    private GradientDrawable shape(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke((int) (1.5f * dp), ACCENT);
        d.setCornerRadius(14 * dp);
        return d;
    }

    private void addBubble() {
        TextView v = new TextView(this);
        v.setText("\u264F");
        v.setTextSize(20);
        v.setTextColor(Color.WHITE);
        v.setGravity(Gravity.CENTER);
        v.setBackground(shape(0xee1a0704));
        final WindowManager.LayoutParams p = params((int) (44 * dp), (int) (44 * dp), 0);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.y = (int) (90 * dp);
        v.setOnTouchListener(new View.OnTouchListener() {
            float x, y; int sx, sy; boolean moved;
            @Override public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    x = e.getRawX(); y = e.getRawY(); sx = p.x; sy = p.y; moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - x, dy = e.getRawY() - y;
                    if (Math.hypot(dx, dy) > 8 * dp) moved = true;
                    if (moved) { p.x = sx + (int) dx; p.y = sy + (int) dy; wm.updateViewLayout(view, p); }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) openPanel();
                return true;
            }
        });
        bubble = v;
        wm.addView(bubble, p);
    }

    private LinearLayout wing(int side) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(shape(0xe60b0403));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (8 * dp), (int) (8 * dp), (int) (8 * dp), (int) (8 * dp));
        scroll.addView(col);
        panel.addView(scroll, new FrameLayout.LayoutParams((int) (150 * dp), -1, side));
        scroll.setTranslationX((side == Gravity.LEFT ? -150 : 150) * dp);
        scroll.animate().translationX(0).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        return col;
    }

    private void button(LinearLayout col, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(shape(0xff2a0f0b));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = (int) (6 * dp);
        col.addView(b, p);
    }

    private void openPanel() {
        if (panel != null) return;
        panel = new FrameLayout(this);
        panel.setOnClickListener(v -> closePanel());
        LinearLayout left = wing(Gravity.LEFT), right = wing(Gravity.RIGHT);
        info = new TextView(this);
        info.setTextColor(Color.WHITE);
        info.setPadding(0, 0, 0, (int) (8 * dp));
        left.addView(info);
        button(left, "Crosshair", () -> { closePanel(); crosshairMenu(); });
        button(left, "Rekam / stop", () -> {
            closePanel();
            if (RecordService.active) stopService(new Intent(this, RecordService.class));
            else open(new Intent(this, RecordAsk.class));
        });
        button(left, smooth() ? "Layar lancar: NYALA" : "Layar lancar: MATI", this::toggleSmooth);
        button(left, "Screenshot", () -> {
            closePanel();
            if (RecordService.active) toast("Stop rekaman dulu");
            else open(new Intent(this, RecordAsk.class).putExtra("shot", true));
        });
        button(left, "Bersihkan RAM", this::cleanRam);
        button(right, "Tes ping", this::ping);
        button(right, "Wi-Fi", () -> { closePanel(); open(new Intent(Settings.ACTION_WIFI_SETTINGS)); });
        button(right, "Hemat baterai", () -> { closePanel(); open(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)); });
        button(right, "Senyap notif", this::toggleDnd);
        button(left, "Volume +", () -> volume(android.media.AudioManager.ADJUST_RAISE));
        button(left, "Volume −", () -> volume(android.media.AudioManager.ADJUST_LOWER));
        button(right, "Kecerahan", this::brightness);
        button(right, "Layar tetap nyala", this::keepOn);
        button(right, "Mode Performa", () -> gameMode("performance"));
        button(right, "Mode Baterai", () -> gameMode("battery"));
        button(right, "Mode Standar", () -> gameMode("standard"));
        button(right, "ANGLE nyala", () -> angle(true));
        button(right, "ANGLE mati", () -> angle(false));
        button(right, "Tutup panel", this::closePanel);
        button(right, "Matikan", this::stopSelf);
        wm.addView(panel, params(-1, -1, 0));
        refresh.run();
    }

    private void closePanel() {
        main.removeCallbacks(refresh);
        if (panel != null) { wm.removeView(panel); panel = null; }
    }

    private void open(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { toast("Tidak didukung di HP ini"); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int pref(String key, int fallback) { return prefs.getInt(key, fallback); }

    private void set(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        if (cross != null) showCrosshair();
    }

    private void showCrosshair() {
        int size = (int) ((pref("size", 27) * 2 + 8) * dp);
        WindowManager.LayoutParams p = params(size, size,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        p.gravity = Gravity.CENTER;
        p.x = pref("x", 200) - 200;
        p.y = pref("y", 200) - 200;
        p.alpha = 0.8f; // Android 12+ keeps touches passing through at this opacity
        if (cross != null) { wm.updateViewLayout(cross, p); cross.invalidate(); return; }
        cross = new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                if (pref("outline", 1) == 1) draw(c, Color.BLACK, (pref("thick", 2) + 2) * dp);
                draw(c, colors[pref("color", 0)], pref("thick", 2) * dp);
            }
            private void draw(Canvas c, int tint, float width) {
                float x = getWidth() / 2f, y = getHeight() / 2f, r = pref("size", 27) * dp / 2;
                int style = pref("style", 0);
                paint.setColor(tint);
                paint.setStrokeWidth(width);
                paint.setStyle(Paint.Style.STROKE);
                if (style == 0) c.drawCircle(x, y, r * 0.7f, paint);
                if (style == 0 || style == 2) {
                    c.drawLine(x - r, y, x - r / 3, y, paint);
                    c.drawLine(x + r / 3, y, x + r, y, paint);
                    c.drawLine(x, y - r, x, y - r / 3, paint);
                    c.drawLine(x, y + r / 3, x, y + r, paint);
                }
                if (style == 3) {
                    c.drawLine(x - r / 2, y + r / 2, x, y, paint);
                    c.drawLine(x, y, x + r / 2, y + r / 2, paint);
                } else {
                    paint.setStyle(Paint.Style.FILL);
                    c.drawCircle(x, y, width, paint);
                }
            }
        };
        wm.addView(cross, p);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        parent.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    private void cell(LinearLayout row, String text, int tint, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(tint);
        b.setBackground(shape(0xff1d0b08));
        b.setOnClickListener(v -> action.run());
        row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void slider(LinearLayout col, String label, String key, int min, int max, int fallback) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setText(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(pref(key, fallback) - min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int value, boolean user) { if (user) set(key, value + min); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        col.addView(t);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    }

    private void closeDialog() {
        if (dialog != null) { wm.removeView(dialog); dialog = null; }
    }

    private void crosshairMenu() {
        closeDialog();
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(shape(0xf20c0504));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * dp);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        LinearLayout top = row(col);
        cell(top, cross == null ? "Crosshair: MATI" : "Crosshair: NYALA", Color.WHITE, () -> {
            if (cross == null) showCrosshair(); else { wm.removeView(cross); cross = null; }
            crosshairMenu();
        });
        cell(top, "Tutup", Color.WHITE, this::closeDialog);
        LinearLayout styles = row(col);
        String[] icons = {"\u2295", "\u2022", "+", "^"};
        for (int i = 0; i < icons.length; i++) {
            final int n = i;
            cell(styles, icons[i], colors[pref("color", 0)], () -> set("style", n));
        }
        LinearLayout dots = row(col);
        for (int i = 0; i < colors.length; i++) {
            final int n = i;
            cell(dots, "\u25CF", colors[i], () -> { set("color", n); crosshairMenu(); });
        }
        slider(col, "Ukuran", "size", 8, 60, 27);
        slider(col, "Tebal", "thick", 1, 6, 2);
        slider(col, "Geser kiri / kanan", "x", 0, 400, 200);
        slider(col, "Geser atas / bawah", "y", 0, 400, 200);
        LinearLayout bottom = row(col);
        cell(bottom, "Garis tepi", Color.WHITE, () -> set("outline", 1 - pref("outline", 1)));
        cell(bottom, "Reset posisi", Color.WHITE, () -> { set("x", 200); set("y", 200); crosshairMenu(); });
        dialog = scroll;
        wm.addView(dialog, params((int) (320 * dp), (int) Math.min(380 * dp,
                getResources().getDisplayMetrics().heightPixels * 0.92f), 0));
    }

    private boolean smooth() {
        return ((WindowManager.LayoutParams) bubble.getLayoutParams()).preferredDisplayModeId != 0;
    }

    private void toggleSmooth() {
        Display screen = wm.getDefaultDisplay();
        Display.Mode now = screen.getMode(), best = now;
        for (Display.Mode mode : screen.getSupportedModes())
            if (mode.getPhysicalWidth() == now.getPhysicalWidth()
                    && mode.getPhysicalHeight() == now.getPhysicalHeight()
                    && mode.getRefreshRate() > best.getRefreshRate()) best = mode;
        if (best.getRefreshRate() < 61) {
            toast("Layar HP ini hanya mendukung 60 Hz");
            return;
        }
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) bubble.getLayoutParams();
        p.preferredDisplayModeId = smooth() ? 0 : best.getModeId();
        wm.updateViewLayout(bubble, p);
        toast(p.preferredDisplayModeId == 0 ? "Refresh rate kembali otomatis"
                : "Meminta " + Math.round(best.getRefreshRate()) + " Hz ke sistem");
        closePanel();
    }

    private boolean hot;
    private final Runnable heat = new Runnable() {
        @Override public void run() {
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int t = b == null ? 0 : b.getIntExtra("temperature", 0) / 10;
            if (t >= 43 && !hot) toast("HP panas (" + t + "°C). Istirahat dulu.");
            hot = t >= 43 || (hot && t >= 40);
            main.postDelayed(this, 30000);
        }
    };

    private void volume(int direction) {
        getSystemService(android.media.AudioManager.class).adjustStreamVolume(
                android.media.AudioManager.STREAM_MUSIC, direction, android.media.AudioManager.FLAG_SHOW_UI);
    }

    private void brightness() {
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) bubble.getLayoutParams();
        float v = p.screenBrightness;
        p.screenBrightness = v < 0 ? 0.5f : v < 0.6f ? 0.75f : v < 0.9f ? 1f : -1f;
        wm.updateViewLayout(bubble, p);
        toast(p.screenBrightness < 0 ? "Kecerahan otomatis"
                : "Kecerahan dikunci " + Math.round(p.screenBrightness * 100) + "%");
    }

    private void keepOn() {
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) bubble.getLayoutParams();
        p.flags ^= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        wm.updateViewLayout(bubble, p);
        toast((p.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
                ? "Layar tetap nyala" : "Layar mati otomatis seperti biasa");
    }

    private interface Job { String run(); }

    private void shizuku(Job job) {
        String problem = Shell.check();
        if (problem != null) { closePanel(); toast(problem); return; }
        new Thread(() -> {
            String result = job.run();
            main.post(() -> toast(result));
        }).start();
    }

    private String game() {
        return getSharedPreferences("game", MODE_PRIVATE).getString("pkg", "");
    }

    private void gameMode(String mode) {
        String pkg = game();
        if (Build.VERSION.SDK_INT < 31) { toast("Mode game butuh Android 12+"); return; }
        if (!pkg.matches("[A-Za-z0-9._]+")) { toast("Buka game dari RV SPACE dulu"); return; }
        shizuku(() -> Shell.run("cmd game mode " + mode + " " + pkg) == null
                ? "HP atau game ini tidak mendukung mode tersebut" : "Perintah mode " + mode + " terkirim");
    }

    private void angle(boolean on) {
        String pkg = game();
        if (!pkg.matches("[A-Za-z0-9._]+")) { toast("Buka game dari RV SPACE dulu"); return; }
        shizuku(() -> {
            if (!"true".equals(Shell.run("getprop ro.gfx.angle.supported"))) return "HP ini tidak mendukung ANGLE";
            String cmd = on
                    ? "settings put global angle_gl_driver_selection_pkgs " + pkg
                        + " && settings put global angle_gl_driver_selection_values angle"
                    : "settings delete global angle_gl_driver_selection_pkgs"
                        + " && settings delete global angle_gl_driver_selection_values";
            return Shell.run(cmd) == null ? "Gagal mengubah ANGLE" : "Tersimpan. Tutup lalu buka lagi gamenya.";
        });
    }

    private ActivityManager.MemoryInfo memory() {
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(mem);
        return mem;
    }

    private void cleanRam() {
        if (Build.VERSION.SDK_INT >= 34) {
            long free = memory().availMem / 1048576;
            shizuku(() -> Shell.run("am kill-all") == null ? "Gagal membersihkan RAM"
                    : "RAM bebas: " + free + " → " + memory().availMem / 1048576 + " MB");
            return;
        }
        long before = memory().availMem;
        ActivityManager am = getSystemService(ActivityManager.class);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0))
            if (!r.activityInfo.packageName.equals(getPackageName()))
                am.killBackgroundProcesses(r.activityInfo.packageName);
        main.postDelayed(() -> toast("RAM bebas: " + before / 1048576 + " → " + memory().availMem / 1048576 + " MB"), 1000);
    }

    private void ping() {
        toast("Mengetes ping...");
        new Thread(() -> {
            String result = "Tidak ada balasan ping";
            try {
                java.lang.Process p = Runtime.getRuntime().exec(new String[]{"ping", "-c", "4", "-W", "2", "1.1.1.1"});
                BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line;
                while ((line = in.readLine()) != null)
                    if (line.contains("min/avg/max")) result = "Ping rata-rata " + line.split("/")[4] + " ms";
                in.close();
            } catch (Exception ignored) { }
            final String text = result;
            main.post(() -> toast(text));
        }).start();
    }

    private void toggleDnd() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.isNotificationPolicyAccessGranted()) {
            closePanel();
            open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            return;
        }
        boolean off = nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        nm.setInterruptionFilter(off ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        toast(off ? "Notifikasi disenyapkan" : "Notifikasi normal");
    }

    @Override public void onDestroy() {
        if (wm != null) {
            main.removeCallbacksAndMessages(null);
            closePanel();
            closeDialog();
            if (cross != null) wm.removeView(cross);
            if (bubble != null) wm.removeView(bubble);
        }
        super.onDestroy();
    }
}
