package com.thonywild.thonycom.network;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Lo que entra en el QR: credenciales del hotspot del líder + la clave para cifrar la rodada. */
public class CodigoRodada {

    public final int idRodada;
    public final String ssid;
    public final String contrasena;
    public final String claveRodada;

    public CodigoRodada(int idRodada, String ssid, String contrasena, String claveRodada) {
        this.idRodada = idRodada;
        this.ssid = ssid;
        this.contrasena = contrasena;
        this.claveRodada = claveRodada;
    }

    public String aTexto() {
        String crudo = idRodada + "|" + ssid + "|" + contrasena + "|" + claveRodada;
        return Base64.getEncoder().encodeToString(crudo.getBytes(StandardCharsets.UTF_8));
    }

    /** Null si el texto no viene de un QR de esta app (código corrupto o de otra versión). */
    public static CodigoRodada desdeTexto(String texto) {
        try {
            if (texto == null || texto.length() > 2048) return null;
            String crudo = new String(Base64.getDecoder().decode(texto), StandardCharsets.UTF_8);
            String[] partes = crudo.split("\\|", 4);
            if (partes.length != 4 || partes[1].trim().isEmpty()
                    || partes[2].trim().isEmpty() || partes[3].trim().isEmpty()) {
                return null;
            }
            int id = Integer.parseInt(partes[0]);
            if (id < 0) return null;
            return new CodigoRodada(id, partes[1], partes[2], partes[3]);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
