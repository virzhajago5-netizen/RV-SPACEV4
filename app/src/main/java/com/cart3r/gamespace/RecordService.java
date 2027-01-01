package com.cart3r.gamespace;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.display.*;
import android.media.MediaRecorder;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.widget.Toast;
import java.io.File;

public class RecordService extends Service {
    static boolean active;
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private ParcelFileDescriptor file;
    private Uri uri;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || active) return START_NOT_STICKY;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("rec", "Rekam layar", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "rec")
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setContentTitle("RV SPACE sedang merekam").build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(2, n);
        try {
            projection = getSystemService(MediaProjectionManager.class)
                    .getMediaProjection(intent.getIntExtra("code", 0), (Intent) intent.getParcelableExtra("data"));
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            }, new Handler(Looper.getMainLooper()));
            DisplayMetrics m = getResources().getDisplayMetrics();
            if (intent.getBooleanExtra("shot", false)) {
                screenshot(m);
                return START_NOT_STICKY;
            }
            float scale = Math.min(1f, 1280f / Math.max(m.widthPixels, m.heightPixels));
            int w = (int) (m.widthPixels * scale) / 16 * 16;
            int h = (int) (m.heightPixels * scale) / 16 * 16;

            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            String name = "virz_" + System.currentTimeMillis() + ".mp4";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/VirzSpace");
                uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                file = getContentResolver().openFileDescriptor(uri, "w");
                recorder.setOutputFile(file.getFileDescriptor());
            } else {
                recorder.setOutputFile(new File(getExternalFilesDir(null), name).getAbsolutePath());
            }
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(w, h);
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(6000000);
            recorder.prepare();
            display = projection.createVirtualDisplay("virz", w, h, m.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
            recorder.start();
            active = true;
            Toast.makeText(this, "Mulai merekam (tanpa suara)", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Rekam gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private android.media.ImageReader reader;

    private void screenshot(DisplayMetrics m) {
        final int w = m.widthPixels, h = m.heightPixels;
        reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("shot", w, h, m.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, null);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try (android.media.Image image = reader.acquireLatestImage()) {
                android.media.Image.Plane plane = image.getPlanes()[0];
                android.graphics.Bitmap full = android.graphics.Bitmap.createBitmap(
                        plane.getRowStride() / plane.getPixelStride(), h, android.graphics.Bitmap.Config.ARGB_8888);
                full.copyPixelsFromBuffer(plane.getBuffer());
                save(android.graphics.Bitmap.createBitmap(full, 0, 0, w, h));
                Toast.makeText(this, "Screenshot tersimpan", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Screenshot gagal", Toast.LENGTH_SHORT).show();
            }
            stopSelf();
        }, 700);
    }

    private void save(android.graphics.Bitmap bitmap) throws java.io.IOException {
        String name = "vspace_" + System.currentTimeMillis() + ".png";
        java.io.OutputStream out;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VSpace");
            out = getContentResolver().openOutputStream(
                    getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v));
        } else {
            out = new java.io.FileOutputStream(new File(getExternalFilesDir(null), name));
        }
        try (java.io.OutputStream o = out) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Override public void onDestroy() {
        if (reader != null) reader.close();
        boolean saved = false;
        if (active) {
            try { recorder.stop(); saved = true; } catch (RuntimeException ignored) { }
        }
        active = false;
        if (display != null) display.release();
        if (recorder != null) recorder.release();
        if (projection != null) projection.stop();
        try { if (file != null) file.close(); } catch (Exception ignored) { }
        if (!saved && uri != null) getContentResolver().delete(uri, null, null);
        if (saved) Toast.makeText(this, "Rekaman tersimpan", Toast.LENGTH_SHORT).show();
        super.onDestroy();
    }
}
