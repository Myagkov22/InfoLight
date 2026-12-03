package ua.krivbas.info;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Віддає картинку графіка іншим застосункам (Viber, Telegram…) лише на читання. */
public class ShareProvider extends ContentProvider {
    public static final String AUTH = "ua.krivbas.info.share";

    static File file(android.content.Context c) {
        File d = new File(c.getCacheDir(), "share");
        d.mkdirs();
        return new File(d, "grafik.png");
    }

    public static Uri uri() { return Uri.parse("content://" + AUTH + "/grafik.png"); }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"grafik.png".equals(uri.getLastPathSegment())) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/png"; }

    @Override public Cursor query(Uri uri, String[] proj, String sel, String[] args, String sort) {
        MatrixCursor m = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        m.addRow(new Object[]{"InfoLight-grafik.png", file(getContext()).length()});
        return m;
    }

    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
