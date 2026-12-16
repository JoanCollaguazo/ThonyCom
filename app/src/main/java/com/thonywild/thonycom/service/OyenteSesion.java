package com.thonywild.thonycom.service;

import android.graphics.Bitmap;

/** Lo que la pantalla necesita saber mientras se crea o se une a una rodada. */
public interface OyenteSesion {
    void onCodigoListo(String codigoTexto, Bitmap qr);
    void onEstadoConexion(int companerosConfirmados, boolean cascoConectado);
    void onError(String mensaje);
    default void onEstadoAlerta(String mensaje, boolean confirmado) {}
}
