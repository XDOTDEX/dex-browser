package com.xdotdex.dexbrowser;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

// Serves the downloaded update APK to the system installer.
// Only .apk files directly inside the app-specific Download folder
// (where DownloadManager puts the update) can be opened; the provider
// is not exported and access is granted per-URI by the install intent.
public class UpdateFileProvider extends ContentProvider {

    @Override public boolean onCreate() { return true; }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("\\")
                || !name.toLowerCase().endsWith(".apk"))
            throw new FileNotFoundException("Invalid update file");
        File dir = getContext() == null ? null
            : getContext().getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) throw new FileNotFoundException("No download dir");
        try {
            File file = new File(dir, name);
            if (!dir.getCanonicalPath().equals(
                    file.getCanonicalFile().getParent()))
                throw new FileNotFoundException("Invalid update path");
            if (!file.exists() || file.length() == 0)
                throw new FileNotFoundException("Update file missing");
            return file;
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException("Update file unavailable");
        }
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        if (mode != null && mode.contains("w"))
            throw new FileNotFoundException("Read-only");
        return ParcelFileDescriptor.open(
            resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] projection,
            String selection, String[] selectionArgs, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(
            new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            File file = resolve(uri);
            cursor.addRow(new Object[]{file.getName(), file.length()});
        } catch (Exception ignored) {}
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues values,
            String selection, String[] selectionArgs) { return 0; }
    @Override public int delete(Uri uri, String selection,
            String[] selectionArgs) { return 0; }
}
