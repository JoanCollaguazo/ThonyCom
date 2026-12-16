package com.thonywild.thonycom.ui;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.thonywild.thonycom.R;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Deja pasar la app a otro teléfono sin Play Store: copia el APK instalado a un
 * archivo propio (compartir el original de /data/app no está permitido) y abre
 * el selector de Android, que ofrece Bluetooth, WhatsApp, Drive, Nearby Share, etc.
 * según lo que tenga instalado el teléfono.
 */
public class CompartirApp {

    private CompartirApp() {
    }

    public static void compartir(Context contexto) {
        try {
            ApplicationInfo info = contexto.getPackageManager()
                    .getApplicationInfo(contexto.getPackageName(), 0);
            if (info.splitSourceDirs != null && info.splitSourceDirs.length > 0) {
                Toast.makeText(contexto, R.string.error_compartir_app_dividida,
                        Toast.LENGTH_LONG).show();
                return;
            }

            File origen = new File(info.sourceDir);
            File destino = new File(contexto.getCacheDir(), "ThonyCom.apk");
            copiarArchivo(origen, destino);

            Uri uri = FileProvider.getUriForFile(
                    contexto, contexto.getPackageName() + ".fileprovider", destino);

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/vnd.android.package-archive");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.setClipData(ClipData.newUri(
                    contexto.getContentResolver(), "ThonyCom.apk", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            contexto.startActivity(Intent.createChooser(
                    intent, contexto.getString(R.string.compartir_app_titulo)));
        } catch (IOException | PackageManager.NameNotFoundException error) {
            Toast.makeText(contexto, R.string.error_compartir_app, Toast.LENGTH_SHORT).show();
        }
    }

    private static void copiarArchivo(File origen, File destino) throws IOException {
        try (InputStream entrada = new FileInputStream(origen);
             FileOutputStream salida = new FileOutputStream(destino)) {
            byte[] bufer = new byte[8192];
            int leidos;
            while ((leidos = entrada.read(bufer)) != -1) {
                salida.write(bufer, 0, leidos);
            }
        }
    }
}
