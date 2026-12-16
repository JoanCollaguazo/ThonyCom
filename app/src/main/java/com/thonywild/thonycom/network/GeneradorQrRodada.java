package com.thonywild.thonycom.network;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

public class GeneradorQrRodada {

    public Bitmap generar(String contenido, int tamanoPixeles) {
        try {
            QRCodeWriter escritor = new QRCodeWriter();
            BitMatrix matriz = escritor.encode(contenido, BarcodeFormat.QR_CODE, tamanoPixeles, tamanoPixeles);
            Bitmap bitmap = Bitmap.createBitmap(tamanoPixeles, tamanoPixeles, Bitmap.Config.RGB_565);
            for (int x = 0; x < tamanoPixeles; x++) {
                for (int y = 0; y < tamanoPixeles; y++) {
                    bitmap.setPixel(x, y, matriz.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (WriterException error) {
            return null;
        }
    }
}
