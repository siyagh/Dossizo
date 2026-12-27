package com.siyagh.dossizo;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Sert photo.jpg, signature.jpg et cv.pdf, dessinés à la demande.
 * En Java, car l'APK de test tourne ici seul, sans la bibliothèque standard de Kotlin.
 */
public class SharingProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        File file = new File(getContext().getCacheDir(), name);
        try (OutputStream out = new FileOutputStream(file)) {
            if (name.endsWith(".pdf")) writePdf(out);
            else if (name.startsWith("signature")) signature().compress(Bitmap.CompressFormat.JPEG, 95, out);
            else photo().compress(Bitmap.CompressFormat.JPEG, 95, out);
        } catch (IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private static Bitmap photo() {
        Bitmap bitmap = Bitmap.createBitmap(2400, 1800, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 2400, 1800, Color.rgb(90, 140, 200), Color.rgb(240, 200, 150), Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        paint.setShader(null);
        for (int i = 0; i < 4000; i++) {
            paint.setColor(Color.rgb(i * 37 % 256, i * 91 % 256, i * 53 % 256));
            canvas.drawCircle(i * 577 % 2400, i * 349 % 1800, 6 + i % 30, paint);
        }
        return bitmap;
    }

    private static Bitmap signature() {
        Bitmap bitmap = Bitmap.createBitmap(1200, 500, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(205, 200, 190));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(20, 30, 110));
        paint.setStrokeWidth(12);
        for (int i = 0; i < 40; i++) {
            canvas.drawLine(150 + i * 22, 250 + (i % 5) * 30, 172 + i * 22, 250 + ((i + 1) % 5) * 30, paint);
        }
        return bitmap;
    }

    private static void writePdf(OutputStream out) throws IOException {
        PdfDocument document = new PdfDocument();
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
        Paint paint = new Paint();
        paint.setTextSize(24);
        page.getCanvas().drawText("Curriculum vitae", 72, 72, paint);
        document.finishPage(page);
        document.writeTo(out);
        document.close();
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        MatrixCursor cursor = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME});
        cursor.addRow(new Object[] {uri.getLastPathSegment()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return uri.getPath().endsWith(".pdf") ? "application/pdf" : "image/jpeg";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }
}
