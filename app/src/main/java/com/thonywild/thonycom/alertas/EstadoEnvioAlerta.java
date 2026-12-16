package com.thonywild.thonycom.alertas;

/** Confirmación de recepción por los participantes conocidos al enviar, no de reproducción de voz. */
public final class EstadoEnvioAlerta {
    public final Alerta alerta;
    public final int secuencia;
    public final int recibidos;
    public final int total;
    public final boolean terminado;

    public EstadoEnvioAlerta(Alerta alerta, int secuencia, int recibidos, int total, boolean terminado) {
        this.alerta = alerta;
        this.secuencia = secuencia;
        this.recibidos = recibidos;
        this.total = total;
        this.terminado = terminado;
    }

    public boolean confirmadoPorTodos() { return total > 0 && recibidos == total; }
}
