package com.cart3r.gamespace;

import android.content.pm.PackageManager;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import rikka.shizuku.Shizuku;

/** Runs a fixed command with Shizuku (shell user, no root). */
final class Shell {
    /** Returns null when Shizuku is ready, otherwise what the user must do. */
    static String check() {
        try {
            if (!Shizuku.pingBinder()) return "Install dan jalankan aplikasi Shizuku dulu";
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1);
                return "Izinkan RV SPACE di Shizuku, lalu coba lagi";
            }
            return null;
        } catch (Exception e) {
            return "Versi Shizuku tidak didukung";
        }
    }

    /** Output of the command, or null if it failed. Call off the main thread. */
    static String run(String command) {
        try {
            java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", command + " 2>&1"}, null, null);
            StringBuilder out = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = in.readLine()) != null) out.append(line).append('\n');
            }
            return p.waitFor() == 0 ? out.toString().trim() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
