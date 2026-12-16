package com.thonywild.thonycom.network;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FormatoPaqueteTest {

    @Test
    public void serializarYDeserializarConservaTodosLosCampos() {
        byte[] payload = {1, 2, 3, 4, 5};
        FormatoPaquete original = new FormatoPaquete(
                42, 7, 100, 123456789L, FormatoPaquete.Tipo.VOZ, FormatoPaquete.Canal.STAFF, 3, payload);

        byte[] bytes = original.aBytes();
        FormatoPaquete reconstruido = FormatoPaquete.desdeBytes(bytes, bytes.length);

        assertEquals(original.idRodada, reconstruido.idRodada);
        assertEquals(original.idEmisor, reconstruido.idEmisor);
        assertEquals(original.numeroSecuencia, reconstruido.numeroSecuencia);
        assertEquals(original.marcaTiempoMs, reconstruido.marcaTiempoMs);
        assertEquals(original.tipo, reconstruido.tipo);
        assertEquals(original.canal, reconstruido.canal);
        assertEquals(original.ttl, reconstruido.ttl);
        assertArrayEquals(original.payload, reconstruido.payload);
    }

    @Test
    public void datosMasCortosQueLaCabeceraSeDescartan() {
        byte[] basura = {1, 2, 3};
        assertNull(FormatoPaquete.desdeBytes(basura, basura.length));
    }
}
