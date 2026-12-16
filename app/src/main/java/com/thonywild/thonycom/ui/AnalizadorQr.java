package com.thonywild.thonycom.ui;

import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.ChecksumException;
import com.google.zxing.FormatException;
import com.google.zxing.NotFoundException;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.thonywild.thonycom.network.CodigoRodada;

import java.nio.ByteBuffer;

/** Lee únicamente códigos de rodada y mantiene la cámara abierta ante otros QR. */
public class AnalizadorQr implements ImageAnalysis.Analyzer {

    public interface OyenteQr {
        void onQrDetectado(String contenido);
        void onQrInvalido();
    }

    private final QRCodeReader lector = new QRCodeReader();
    private final OyenteQr oyente;
    private volatile boolean activo = true;
    private String ultimoInvalido;
    private long avisoAnterior;

    public AnalizadorQr(OyenteQr oyente) {
        this.oyente = oyente;
    }

    public void detener() {
        activo = false;
    }

    @Override
    public void analyze(@NonNull ImageProxy imagen) {
        try {
            if (!activo) return;
            byte[] planoY = extraerPlanoY(imagen);
            PlanarYUVLuminanceSource fuente = new PlanarYUVLuminanceSource(
                    planoY, imagen.getWidth(), imagen.getHeight(),
                    0, 0, imagen.getWidth(), imagen.getHeight(), false);
            Result resultado = lector.decode(new BinaryBitmap(new HybridBinarizer(fuente)));
            String contenido = resultado.getText();
            if (!activo) return;
            if (CodigoRodada.desdeTexto(contenido) == null) {
                long ahora = SystemClock.elapsedRealtime();
                if (!contenido.equals(ultimoInvalido) || ahora - avisoAnterior >= 5000) {
                    ultimoInvalido = contenido;
                    avisoAnterior = ahora;
                    oyente.onQrInvalido();
                }
                return;
            }
            activo = false;
            oyente.onQrDetectado(contenido);
        } catch (NotFoundException | ChecksumException | FormatException sinQrEnEsteFrame) {
            // El siguiente fotograma puede contener un QR legible.
        } finally {
            lector.reset();
            imagen.close();
        }
    }

    private static byte[] extraerPlanoY(ImageProxy imagen) {
        ImageProxy.PlaneProxy plano = imagen.getPlanes()[0];
        ByteBuffer buffer = plano.getBuffer().duplicate();
        int inicio = buffer.position();
        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        int saltoFila = plano.getRowStride();
        int saltoPixel = plano.getPixelStride();
        byte[] datos = new byte[ancho * alto];
        for (int y = 0; y < alto; y++) {
            int posicion = inicio + y * saltoFila;
            if (saltoPixel == 1) {
                buffer.position(posicion);
                buffer.get(datos, y * ancho, ancho);
            } else {
                for (int x = 0; x < ancho; x++) {
                    datos[y * ancho + x] = buffer.get(posicion + x * saltoPixel);
                }
            }
        }
        return datos;
    }
}
