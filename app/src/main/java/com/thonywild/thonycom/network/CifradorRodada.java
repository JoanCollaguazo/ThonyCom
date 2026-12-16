package com.thonywild.thonycom.network;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Cifra cada paquete con AES-GCM usando una clave derivada de la clave de la rodada (del QR). */
public class CifradorRodada {

    private static final String ALGORITMO = "AES/GCM/NoPadding";
    private static final int TAMANO_IV_BYTES = 12;
    private static final int TAMANO_TAG_BITS = 128;

    private final SecretKeySpec claveSecreta;
    private final SecureRandom aleatorio = new SecureRandom();

    public CifradorRodada(String claveRodada) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] claveDerivada = sha256.digest(claveRodada.getBytes(StandardCharsets.UTF_8));
            claveSecreta = new SecretKeySpec(claveDerivada, "AES");
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("SHA-256 no disponible", error);
        }
    }

    public byte[] cifrar(byte[] datosClaros) {
        try {
            byte[] iv = new byte[TAMANO_IV_BYTES];
            aleatorio.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITMO);
            cipher.init(Cipher.ENCRYPT_MODE, claveSecreta, new GCMParameterSpec(TAMANO_TAG_BITS, iv));
            byte[] cifrado = cipher.doFinal(datosClaros);

            byte[] resultado = new byte[iv.length + cifrado.length];
            System.arraycopy(iv, 0, resultado, 0, iv.length);
            System.arraycopy(cifrado, 0, resultado, iv.length, cifrado.length);
            return resultado;
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("No se pudo cifrar el paquete", error);
        }
    }

    /** Devuelve null si el paquete viene corrupto o de una rodada con otra clave. */
    public byte[] descifrar(byte[] datosCifrados) {
        try {
            if (datosCifrados.length < TAMANO_IV_BYTES) {
                return null;
            }
            byte[] iv = new byte[TAMANO_IV_BYTES];
            System.arraycopy(datosCifrados, 0, iv, 0, TAMANO_IV_BYTES);

            Cipher cipher = Cipher.getInstance(ALGORITMO);
            cipher.init(Cipher.DECRYPT_MODE, claveSecreta, new GCMParameterSpec(TAMANO_TAG_BITS, iv));
            return cipher.doFinal(datosCifrados, TAMANO_IV_BYTES, datosCifrados.length - TAMANO_IV_BYTES);
        } catch (GeneralSecurityException error) {
            return null;
        }
    }
}
