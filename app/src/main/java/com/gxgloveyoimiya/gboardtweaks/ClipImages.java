package com.gxgloveyoimiya.gboardtweaks;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import de.robv.android.xposed.XposedBridge;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 把刚拍的照片、Gboard 自己认不出的截图放进剪贴板。
 *
 * Gboard 自带的截图功能监听系统相册，只认路径里带 "screenshot" 的图片。这里另外监听一份，同样只存相册里的
 * 地址，不复制文件；放进去之后和 Gboard 自己放的截图没有区别。
 * 目录名各家系统不一样，所以先看是哪个应用存的，看不到来源时再看目录名和照片信息。
 */
final class ClipImages {
    /** 只管最近这段时间里新增的图片：Gboard 在后台被冻结时，变化通知会晚到 */
    private static final long WINDOW_S = 600;
    private static final long KEEP_MS = 24 * 3600000L;

    interface Sink {
        /** 把相册里的一张图放进剪贴板（主线程） */
        void add(Uri uri, long time) throws Throwable;

        /** 相册里已经删掉的图，从剪贴板里去掉 */
        void remove(Context ctx, String uri) throws Throwable;

        /** 剪贴板里现有条目的地址 */
        Set<String> uris(Context ctx) throws Throwable;
    }

    private static boolean started;

    private final Context ctx;
    private final Sink sink;
    private final Handler worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable scan = this::scan;
    private final Runnable rescan = this::rescan;

    private ClipImages(Context ctx, Sink sink, Handler worker) {
        this.ctx = ctx;
        this.sink = sink;
        this.worker = worker;
    }

    /** 开始监听相册；整个进程只需要一次 */
    static synchronized void start(Context ctx, Sink sink) {
        if (started) return;
        started = true;
        HandlerThread t = new HandlerThread("gbtweaks-clip-images", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        Handler h = new Handler(t.getLooper());
        final ClipImages me = new ClipImages(ctx.getApplicationContext(), sink, h);
        ctx.getContentResolver().registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, new ContentObserver(h) {
            @Override
            public void onChange(boolean self) {
                me.changed();
            }
        });
    }

    private static boolean wanted() {
        return Prefs.on(Prefs.CLIP_PHOTO) || Prefs.on(Prefs.CLIP_SHOTS);
    }

    private void changed() {
        if (!wanted()) return;
        // 存一张图会连着来好几次通知：稍等一下只查一次，过几秒再查一次（相机先占位、后写完）
        worker.removeCallbacks(scan);
        worker.postDelayed(scan, 400);
        worker.removeCallbacks(rescan);
        worker.postDelayed(rescan, 4000);
    }

    // ---------------------------------------------------------------- 记录

    /** 本模块放进剪贴板的图片：地址 -> 放入时间，照片记正数，截图记负数 */
    private static SharedPreferences seen(Context ctx) {
        return ctx.getSharedPreferences("gboardtweaks_clip_images", Context.MODE_PRIVATE);
    }

    static Map<String, ?> added(Context ctx) {
        return seen(ctx).getAll();
    }

    static boolean isPhoto(Map<String, ?> added, String uri) {
        Object v = added.get(uri);
        return v instanceof Long && (Long) v > 0;
    }

    // ---------------------------------------------------------------- 查相册

    private boolean permitted() {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
        return ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void scan() {
        try {
            if (!permitted()) return;
            boolean photos = Prefs.on(Prefs.CLIP_PHOTO), shots = Prefs.on(Prefs.CLIP_SHOTS);
            Map<String, ?> known = added(ctx);
            List<Uri> found = new ArrayList<>();
            SharedPreferences.Editor ed = seen(ctx).edit();
            long now = System.currentTimeMillis();
            String[] cols = Build.VERSION.SDK_INT >= 29
                    ? new String[]{"_id", "_data", "date_added", "datetaken", "owner_package_name"}
                    : new String[]{"_id", "_data", "date_added", "datetaken"};
            try (Cursor c = ctx.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols,
                    "date_added >= ?", new String[]{Long.toString(now / 1000 - WINDOW_S)}, "date_added ASC, _id ASC")) {
                while (c != null && c.moveToNext()) {
                    Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0));
                    if (known.containsKey(uri.toString())) continue;
                    String path = c.getString(1);
                    if (path == null) continue;
                    String owner = cols.length > 4 ? c.getString(4) : null;
                    String low = path.toLowerCase(Locale.ROOT);
                    if (low.contains("pending") || low.contains("trashed")) continue;
                    if (low.contains("screenshot")) continue;   // Gboard 自己会处理
                    boolean shot = isScreenshot(low, owner);
                    if (shot ? !shots : !(photos && isPhoto(uri, low, owner, c.getLong(2) * 1000, c.getLong(3)))) continue;
                    found.add(uri);
                    ed.putLong(uri.toString(), shot ? -now : now);
                }
            }
            if (found.isEmpty()) return;
            ed.commit();    // 先记下再放入：清理时要靠它分辨照片
            main.post(() -> {
                long t = System.currentTimeMillis();
                for (Uri u : found) {
                    try {
                        sink.add(u, t++);   // 时间同时是条目编号，不能重复
                    } catch (Throwable e) {
                        XposedBridge.log(e);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    /** 再查一次新图，并去掉相册里已经删除的 */
    private void rescan() {
        scan();
        try {
            if (!permitted()) return;
            Map<String, ?> known = added(ctx);
            if (known.isEmpty()) return;
            Set<String> inClip = sink.uris(ctx);
            SharedPreferences.Editor ed = seen(ctx).edit();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, ?> e : known.entrySet()) {
                String uri = e.getKey();
                if (inClip.contains(uri)) {
                    if (gone(Uri.parse(uri))) sink.remove(ctx, uri);
                } else if (!(e.getValue() instanceof Long) || now - Math.abs((Long) e.getValue()) > KEEP_MS) {
                    ed.remove(uri);     // 早就不在剪贴板里了，不用再记
                }
            }
            ed.apply();
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private boolean gone(Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{"_id"}, null, null, null)) {
            return c != null && c.getCount() == 0;
        }
    }

    // ---------------------------------------------------------------- 判断

    /** path 是小写的完整路径。Gboard 认得的（含 screenshot）在前面已经排除 */
    static boolean isScreenshot(String path, String owner) {
        if (owner != null && owner.toLowerCase(Locale.ROOT).contains("screenshot")) return true;
        int cut = path.lastIndexOf('/');
        String dir = cut < 0 ? "" : path.substring(0, cut), name = path.substring(cut + 1);
        for (String s : new String[]{"截屏", "截图", "截圖", "螢幕擷取", "スクリーンショット", "스크린샷", "screen_shot", "screen shot", "screencapture"}) {
            if (dir.contains(s) || name.startsWith(s)) return true;
        }
        return false;
    }

    private boolean isPhoto(Uri uri, String path, String owner, long addedMs, long takenMs) {
        if (owner != null) return isCameraApp(owner);
        // 看不到来源：拍摄时间要和存入时间接近，排除旧照片。没有拍摄信息的图，系统会用文件时间代替，
        // 所以还要看照片里的相机信息，排除存到相机目录的下载图
        if (takenMs <= 0 || Math.abs(addedMs - takenMs) > WINDOW_S * 1000) return false;
        return taken(uri, isCameraDir(path));
    }

    static boolean isCameraApp(String owner) {
        return owner.toLowerCase(Locale.ROOT).contains("camera");
    }

    /** DCIM/Camera、DCIM/100MEDIA、相机/照片 等 */
    static boolean isCameraDir(String path) {
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            String p = parts[i];
            if (p.equals("camera") || p.equals("相机") || p.equals("相機")) return true;
            if (i > 0 && parts[i - 1].equals("dcim") && (i == parts.length - 2) && p.matches("\\d{3}[a-z0-9_]{5}")) return true;
        }
        return parts.length > 1 && parts[parts.length - 2].equals("dcim");
    }

    /** 照片信息里有没有相机厂商或型号；不在相机目录里的（anyCamera 为 false），还要求就是这台手机 */
    private boolean taken(Uri uri, boolean anyCamera) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            ExifInterface x = new ExifInterface(in);
            String make = x.getAttribute(ExifInterface.TAG_MAKE), model = x.getAttribute(ExifInterface.TAG_MODEL);
            if (anyCamera) return make != null || model != null;
            return Build.MODEL.equalsIgnoreCase(model) || Build.MANUFACTURER.equalsIgnoreCase(make) || Build.BRAND.equalsIgnoreCase(make);
        } catch (Exception e) {
            return false;
        }
    }
}
