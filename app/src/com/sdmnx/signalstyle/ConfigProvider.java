package com.sdmnx.signalstyle;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

public class ConfigProvider extends ContentProvider {

    public static final String AUTHORITY = "com.sdmnx.signalstyle.config";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context ctx = getContext();
        Bundle out = new Bundle();
        if (ctx == null) return out;
        SharedPreferences sp = ctx.getSharedPreferences(Config.PREF, Context.MODE_PRIVATE);
        if ("set".equals(method) && extras != null) {
            SharedPreferences.Editor e = sp.edit();
            if (extras.containsKey("keep5g")) e.putBoolean(Config.KEY_KEEP_5G, extras.getBoolean("keep5g"));
            if (extras.containsKey("arrows")) e.putBoolean(Config.KEY_ARROWS, extras.getBoolean("arrows"));
            if (extras.containsKey("margin")) e.putInt(Config.KEY_MARGIN, extras.getInt("margin"));
            e.apply();
            try {
                ctx.getContentResolver().notifyChange(Config.CONFIG_URI, null);
            } catch (Throwable ignored) { }
        }
        out.putBoolean("keep5g", sp.getBoolean(Config.KEY_KEEP_5G, false));
        out.putBoolean("arrows", sp.getBoolean(Config.KEY_ARROWS, false));
        out.putInt("margin", sp.getInt(Config.KEY_MARGIN, 0));
        return out;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
