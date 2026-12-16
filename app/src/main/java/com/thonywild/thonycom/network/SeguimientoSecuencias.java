package com.thonywild.thonycom.network;

/** Cuenta paquetes únicos por emisor sin usar el orden de llegada para descartar datos. */
final class SeguimientoSecuencias {

    private static final int TAMANO_VENTANA = 512;
    private static final long MEDIO_RANGO = 0x80000000L;

    private final int[] secuenciasRecientes = new int[TAMANO_VENTANA];
    private final boolean[] ocupadas = new boolean[TAMANO_VENTANA];

    private boolean inicializado;
    private int primeraSecuencia;
    private int ultimaSecuencia;
    private long esperados;
    private long recibidos;

    /** Devuelve true solo cuando es un paquete nuevo dentro de la ventana contabilizada. */
    synchronized boolean registrar(int secuencia) {
        if (!inicializado) {
            inicializado = true;
            primeraSecuencia = secuencia;
            ultimaSecuencia = secuencia;
            esperados = 1;
            recibidos = 1;
            recordar(secuencia);
            return true;
        }

        if (estaEnVentana(secuencia)) {
            return false;
        }

        long avance = distanciaAdelante(ultimaSecuencia, secuencia);
        if (avance > 0 && avance < MEDIO_RANGO) {
            ultimaSecuencia = secuencia;
            esperados += avance;
            recibidos++;
            recordar(secuencia);
            return true;
        }

        long retraso = distanciaAdelante(secuencia, ultimaSecuencia);
        long desdeElInicio = distanciaAdelante(primeraSecuencia, secuencia);
        long rangoObservado = distanciaAdelante(primeraSecuencia, ultimaSecuencia);
        if (retraso < TAMANO_VENTANA && desdeElInicio <= rangoObservado
                && desdeElInicio < MEDIO_RANGO) {
            recibidos++;
            recordar(secuencia);
            return true;
        }
        return false;
    }

    synchronized double perdidaPorcentaje() {
        if (!inicializado || esperados == 0) {
            return Double.NaN;
        }
        long perdidos = Math.max(0, esperados - recibidos);
        return 100.0 * perdidos / esperados;
    }

    private boolean estaEnVentana(int secuencia) {
        int indice = Math.floorMod(secuencia, TAMANO_VENTANA);
        return ocupadas[indice] && secuenciasRecientes[indice] == secuencia;
    }

    private void recordar(int secuencia) {
        int indice = Math.floorMod(secuencia, TAMANO_VENTANA);
        secuenciasRecientes[indice] = secuencia;
        ocupadas[indice] = true;
    }

    private static long distanciaAdelante(int desde, int hasta) {
        return Integer.toUnsignedLong(hasta - desde);
    }
}
