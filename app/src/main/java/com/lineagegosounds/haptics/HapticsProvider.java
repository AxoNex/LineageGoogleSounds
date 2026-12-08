package com.lineagegosounds.haptics;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Minimal implementation of the Pixel haptics provider contract used by
 * com.google.android.soundpicker.
 *
 * Google Sounds asks for rows of (metrics_id, title, file_path). The files are
 * the Android 17 vibration XML assets installed by the KernelSU module under
 * /system/media/vibration.
 */
public final class HapticsProvider extends ContentProvider {

    public static final String AUTHORITY = "com.google.android.apps.haptics.provider";
    private static final String RINGTONE_PATH = "/ringtone_vibration_list";
    private static final String NOTIFICATION_PATH = "/notification_vibration_list";
    private static final String[] COLUMNS = {"metrics_id", "title", "file_path"};
    private static final String VIBRATION_ROOT = "/system/media/vibration";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        String path = uri == null ? "" : uri.getPath();
        File dir = new File(VIBRATION_ROOT,
                path != null && path.contains("notification") ? "notification" : "ringtone");

        MatrixCursor cursor = new MatrixCursor(COLUMNS);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".xml"));
        if (files == null || files.length == 0) {
            return cursor;
        }

        List<File> sorted = new ArrayList<>(Arrays.asList(files));
        sorted.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        long id = 1;
        for (File file : sorted) {
            cursor.addRow(new Object[]{
                    id++,
                    titleOf(file.getName()),
                    Uri.fromFile(file).toString()
            });
        }
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        // Returning null is valid: Google Sounds simply skips its preview.
        // Selection still stores the chosen file URI in the ringtone URI.
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.dir/vnd.google.haptics.vibration";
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

    private static String titleOf(String fileName) {
        String name = fileName.endsWith(".xml")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
        name = name.replace('_', ' ').trim();
        if (name.isEmpty()) {
            return fileName;
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
