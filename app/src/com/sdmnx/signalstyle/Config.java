package com.sdmnx.signalstyle;

import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;

public final class Config {

    public static final String PKG  = "com.sdmnx.signalstyle";
    public static final String PREF = "settings";

    public static final String KEY_KEEP_5G = "keep_5g";
    public static final String KEY_ARROWS  = "native_arrows";
    public static final String KEY_MARGIN  = "signalstyle_margin_dp";

    public static final Uri CONFIG_URI =
            Uri.parse("content://com.sdmnx.signalstyle.config/config");

    private static volatile boolean loaded = false;
    private static volatile boolean keep5g = false;
    private static volatile boolean arrows = false;
    private static volatile int margin = 0;

    private static Context appCtx;
    private static boolean watching = false;
    private static WeakReference<ViewGroup> container = new WeakReference<ViewGroup>(null);

    private Config() { }


    public static void init(Context ctx, ViewGroup c) {
        container = new WeakReference<ViewGroup>(c);
        if (appCtx == null) {
            try { appCtx = ctx.getApplicationContext(); } catch (Throwable t) { appCtx = ctx; }
        }
        if (!loaded) reload();
        if (watching) return;
        watching = true;
        try {
            appCtx.getContentResolver().registerContentObserver(CONFIG_URI, false,
                    new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override
                        public void onChange(boolean selfChange) {
                            reload();
                            try { Hook.requestRefresh(); } catch (Throwable ignored) { }
                            ViewGroup vg = container.get();
                            if (vg != null) vg.requestLayout();
                        }
                    });
        } catch (Throwable ignored) { }
    }


    public static void reload() {
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            Bundle b = ctx.getContentResolver().call(CONFIG_URI, "get", null, null);
            if (b != null) {
                keep5g = b.getBoolean("keep5g", false);
                arrows = b.getBoolean("arrows", false);
                margin = b.getInt("margin", 0);
                loaded = true;
            }
        } catch (Throwable ignored) { }
    }

    public static boolean keep5g() { if (!loaded) reload(); return keep5g; }

    public static boolean nativeArrows() { if (!loaded) reload(); return arrows; }

    public static int marginDp() { if (!loaded) reload(); return margin; }
}
