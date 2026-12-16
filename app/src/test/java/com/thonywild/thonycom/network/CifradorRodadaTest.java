package com.thonywild.thonycom.network;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class CifradorRodadaTest {

    @Test
    public void cifrarYDescifrarConLaMismaClaveDevuelveElTextoOriginal() {
        CifradorRodada cifrador = new CifradorRodada("clave-de-la-rodada-123");
        byte[] datos = "hola rodada".getBytes(StandardCharsets.UTF_8);

        byte[] cifrado = cifrador.cifrar(datos);
        byte[] descifrado = cifrador.descifrar(cifrado);

        assertArrayEquals(datos, descifrado);
    }

    @Test
    public void descifrarConOtraClaveDevuelveNull() {
        CifradorRodada cifradorEmisor = new CifradorRodada("clave-correcta");
        CifradorRodada cifradorIntruso = new CifradorRodada("clave-equivocada");
        byte[] cifrado = cifradorEmisor.cifrar("mensaje".getBytes(StandardCharsets.UTF_8));

        assertNull(cifradorIntruso.descifrar(cifrado));
    }

    @Test
    public void descifrarBasuraDevuelveNullSinTronar() {
        CifradorRodada cifrador = new CifradorRodada("clave");
        assertNull(cifrador.descifrar(new byte[]{1, 2, 3}));
    }
}
