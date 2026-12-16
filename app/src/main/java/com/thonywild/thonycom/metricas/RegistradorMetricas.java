package com.thonywild.thonycom.metricas;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Un CSV por rodada, en el almacenamiento propio de la app (no pide permiso). */
public class RegistradorMetricas {

    private static final String ETIQUETA = "RegistradorMetricas";
    private static final String CABECERA =
            "marca_tiempo_ms,id_emisor,perdida_porcentaje,latencia_ms,distancia_metros,bateria_porcentaje\n";

    private final File archivo;

    public RegistradorMetricas(Context contexto) {
        String nombre = "metricas_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".csv";
        File carpeta = contexto.getExternalFilesDir(null);
        archivo = new File(carpeta != null ? carpeta : contexto.getFilesDir(), nombre);
        escribir(CABECERA);
    }

    public void registrar(int idEmisor, double perdidaPorcentaje, long latenciaMs,
                           double distanciaMetros, int bateriaPorcentaje) {
        String fila = String.format(Locale.US, "%d,%d,%s,%d,%s,%d\n",
                System.currentTimeMillis(), idEmisor,
                formatearONulo(perdidaPorcentaje), latenciaMs,
                formatearONulo(distanciaMetros), bateriaPorcentaje);
        escribir(fila);
    }

    private static String formatearONulo(double valor) {
        return Double.isNaN(valor) ? "" : String.format(Locale.US, "%.1f", valor);
    }

    private void escribir(String texto) {
        try (Writer escritor = new FileWriter(archivo, true)) {
            escritor.write(texto);
        } catch (IOException error) {
            Log.w(ETIQUETA, "No se pudo escribir en " + archivo, error);
        }
    }

    public String rutaArchivo() {
        return archivo.getAbsolutePath();
    }
}
