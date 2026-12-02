package com.stretchmod;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

/** Запускается системой до старта игры (через <provider> в манифесте). */
public class StretchProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        try {
            Context c = getContext();
            if (c != null && c.getApplicationContext() instanceof Application) {
                StretchMenu.install((Application) c.getApplicationContext());
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
