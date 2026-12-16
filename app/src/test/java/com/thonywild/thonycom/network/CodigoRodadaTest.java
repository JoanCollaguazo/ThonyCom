package com.thonywild.thonycom.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.BarcodeFormat;


import org.junit.Test;

public class CodigoRodadaTest {

    @Test
    public void elTextoGeneradoSeDecodificaAlMismoCodigo() {
        CodigoRodada original = new CodigoRodada(123, "RODADA-Q8", "contrasena123", "clave-secreta-abc");

        CodigoRodada reconstruido = CodigoRodada.desdeTexto(original.aTexto());

        assertEquals(original.idRodada, reconstruido.idRodada);
        assertEquals(original.ssid, reconstruido.ssid);
        assertEquals(original.contrasena, reconstruido.contrasena);
        assertEquals(original.claveRodada, reconstruido.claveRodada);
    }

    @Test
    public void elQrGeneradoContieneUnCodigoDeRodada() throws Exception {
        CodigoRodada original = new CodigoRodada(123, "RODADA-Q8", "contrasena123", "clave-secreta-abc");
        BitMatrix matriz = new QRCodeWriter().encode(original.aTexto(), BarcodeFormat.QR_CODE, 240, 240);
        byte[] luminancia = new byte[240 * 240];
        for (int y = 0; y < 240; y++) {
            for (int x = 0; x < 240; x++) {
                luminancia[y * 240 + x] = (byte) (matriz.get(x, y) ? 0 : 255);
            }
        }
        PlanarYUVLuminanceSource fuente = new PlanarYUVLuminanceSource(
                luminancia, 240, 240, 0, 0, 240, 240, false);
        String leido = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(fuente))).getText();
        assertEquals(original.aTexto(), leido);
        assertEquals(original.claveRodada, CodigoRodada.desdeTexto(leido).claveRodada);
    }

    @Test
    public void rechazaCodigosIncompletos() {
        assertNull(CodigoRodada.desdeTexto(null));
        assertNull(CodigoRodada.desdeTexto(new CodigoRodada(1, "", "contrasena123", "clave").aTexto()));
        assertNull(CodigoRodada.desdeTexto(new CodigoRodada(1, "red", "", "clave").aTexto()));
        assertNull(CodigoRodada.desdeTexto(new CodigoRodada(-1, "red", "contrasena123", "clave").aTexto()));
    }

    @Test
    public void unTextoQueNoEsBase64DevuelveNull() {
        assertNull(CodigoRodada.desdeTexto("esto no es base64 válido!!"));
    }
}
