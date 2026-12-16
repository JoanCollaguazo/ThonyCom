package com.thonywild.thonycom.network;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import androidx.test.platform.app.InstrumentationRegistry;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.InetAddress;
import java.net.DatagramSocket;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/** Dos instancias en el mismo proceso, cada una en su propio puerto, simulan dos teléfonos por localhost. */
@RunWith(AndroidJUnit4.class)
public class RedRodadaTest {

    private static final int PUERTO_A = 45500;
    private static final int PUERTO_B = 45501;
    private static final String CLAVE_RODADA = "clave-de-prueba";
    private static final int ID_RODADA = 1;

    private RedRodada redA;
    private RedRodada redB;
    private BlockingQueue<byte[]> recibidosEnB;

    @Before
    public void arrancarAmbasRedes() throws Exception {
        recibidosEnB = new ArrayBlockingQueue<>(10);
        redA = new RedRodada(ID_RODADA, 1, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override
            public void onTramaVozLista(int idEmisor, FormatoPaquete.Canal canal, byte[] datosOpus) { }

            @Override
            public void onPaqueteControl(FormatoPaquete paquete) { }
        }, PUERTO_A);

        redB = new RedRodada(ID_RODADA, 2, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override
            public void onTramaVozLista(int idEmisor, FormatoPaquete.Canal canal, byte[] datosOpus) {
                recibidosEnB.offer(datosOpus);
            }

            @Override
            public void onPaqueteControl(FormatoPaquete paquete) { }
        }, PUERTO_B);

        redA.iniciar();
        redB.iniciar();
    }

    @After
    public void detenerAmbasRedes() {
        redA.detener();
        redB.detener();
    }

    @Test
    public void unaTramaEnviadaDeALlegaDecifradaYEnOrdenAB() throws Exception {
        InetAddress localhost = InetAddress.getLoopbackAddress();
        byte[] tramaUno = {10, 20, 30};
        byte[] tramaDos = {40, 50, 60};
        byte[] tramaTres = {70, 80, 90};

        redA.enviarVoz(tramaUno, FormatoPaquete.Canal.GENERAL, localhost, PUERTO_B);
        redA.enviarVoz(tramaDos, FormatoPaquete.Canal.GENERAL, localhost, PUERTO_B);
        redA.enviarVoz(tramaTres, FormatoPaquete.Canal.GENERAL, localhost, PUERTO_B);

        // El búfer de jitter retiene las primeras mientras llena su margen inicial.
        byte[] primeraRecibida = recibidosEnB.poll(2, TimeUnit.SECONDS);
        assertArrayEquals(tramaUno, primeraRecibida);
    }

    @Test
    public void alertaReintentadaYAckLleganAunqueUnControlMasNuevoSeAdelante() throws Exception {
        BlockingQueue<FormatoPaquete> controles = new ArrayBlockingQueue<>(10);
        RedRodada receptor = new RedRodada(ID_RODADA, 7, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override public void onTramaVozLista(int id, FormatoPaquete.Canal canal, byte[] datos) {}
            @Override public void onPaqueteControl(FormatoPaquete paquete) { controles.offer(paquete); }
        }, 45513);
        CifradorRodada cifrador = new CifradorRodada(CLAVE_RODADA);
        try (DatagramSocket emisor = new DatagramSocket()) {
            receptor.iniciar();
            int[] secuencias = {30, 20, 20, 19};
            for (int i = 0; i < secuencias.length; i++) {
                FormatoPaquete.Tipo tipo = i == 1 || i == 2 ? FormatoPaquete.Tipo.ALERTA : FormatoPaquete.Tipo.CONTROL;
                byte[] payload = i == 3
                        ? com.thonywild.thonycom.alertas.ConfirmacionAlerta.serializar(7, 1) : new byte[]{2};
                byte[] datos = cifrador.cifrar(new FormatoPaquete(ID_RODADA, 8, secuencias[i], 0,
                        tipo, FormatoPaquete.Canal.GENERAL, 1, payload).aBytes());
                emisor.send(new java.net.DatagramPacket(datos, datos.length, InetAddress.getLoopbackAddress(), 45513));
                FormatoPaquete recibido = controles.poll(2, TimeUnit.SECONDS);
                assertNotNull("Se descartó una alerta o confirmación por su secuencia", recibido);
                org.junit.Assert.assertEquals(secuencias[i], recibido.numeroSecuencia);
            }
        } finally {
            receptor.detener();
        }
    }

    @Test
    public void unaTramaDeVozDesordenadaNoSeDescartaTrasUnControlMasNuevo() throws Exception {
        BlockingQueue<byte[]> tramas = new ArrayBlockingQueue<>(10);
        BlockingQueue<FormatoPaquete> controles = new ArrayBlockingQueue<>(10);
        RedRodada receptor = new RedRodada(ID_RODADA, 9, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override public void onTramaVozLista(int id, FormatoPaquete.Canal canal, byte[] datos) {
                tramas.offer(datos);
            }
            @Override public void onPaqueteControl(FormatoPaquete paquete) { controles.offer(paquete); }
        }, 45514);
        CifradorRodada cifrador = new CifradorRodada(CLAVE_RODADA);
        try (DatagramSocket emisor = new DatagramSocket()) {
            receptor.iniciar();
            enviarPaquete(emisor, cifrador, receptor, 10, FormatoPaquete.Tipo.VOZ, new byte[]{10});
            enviarPaquete(emisor, cifrador, receptor, 12, FormatoPaquete.Tipo.CONTROL, new byte[]{0});
            enviarPaquete(emisor, cifrador, receptor, 11, FormatoPaquete.Tipo.VOZ, new byte[]{11});
            enviarPaquete(emisor, cifrador, receptor, 13, FormatoPaquete.Tipo.VOZ, new byte[]{13});

            assertArrayEquals(new byte[]{10}, tramas.poll(2, TimeUnit.SECONDS));
            assertArrayEquals(new byte[]{11}, tramas.poll(2, TimeUnit.SECONDS));
            assertArrayEquals(new byte[]{13}, tramas.poll(2, TimeUnit.SECONDS));
            assertEquals(0.0, receptor.perdidaPorcentaje(8), 0.001);
        } finally {
            receptor.detener();
        }
    }

    private static void enviarPaquete(DatagramSocket emisor, CifradorRodada cifrador,
                                      RedRodada receptor, int secuencia,
                                      FormatoPaquete.Tipo tipo, byte[] payload) throws IOException {
        byte[] datos = cifrador.cifrar(new FormatoPaquete(ID_RODADA, 8, secuencia, 0,
                tipo, FormatoPaquete.Canal.GENERAL, 1, payload).aBytes());
        emisor.send(new java.net.DatagramPacket(datos, datos.length, InetAddress.getLoopbackAddress(), 45514));
    }

    @Test
    public void unPaqueteDeOtraRodadaSeIgnora() throws Exception {
        RedRodada redIntrusa = new RedRodada(999, 3, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override
            public void onTramaVozLista(int idEmisor, FormatoPaquete.Canal canal, byte[] datosOpus) { }

            @Override
            public void onPaqueteControl(FormatoPaquete paquete) { }
        }, 45599);
        redIntrusa.iniciar();
        try {
            for (int i = 0; i < 4; i++) {
                redIntrusa.enviarVoz(new byte[]{1}, FormatoPaquete.Canal.GENERAL,
                        InetAddress.getLoopbackAddress(), PUERTO_B);
            }
            assertTrue("no debía llegar nada de una rodada distinta",
                    recibidosEnB.poll(1, TimeUnit.SECONDS) == null);
        } finally {
            redIntrusa.detener();
        }
    }

    @Test
    public void unFalloDeEnvioSeNotificaUnaVezYElCierreNormalNoEsError() throws Exception {
        BlockingQueue<IOException> errores = new ArrayBlockingQueue<>(10);
        RedRodada red = new RedRodada(ID_RODADA, 4, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override public void onTramaVozLista(int id, FormatoPaquete.Canal canal, byte[] datos) {}
            @Override public void onPaqueteControl(FormatoPaquete paquete) {}
            @Override public void onErrorRed(IOException error) { errores.offer(error); }
        }, 45510);
        try {
            red.iniciar(null, InetAddress.getByName("127.0.0.1"));
            // Inyectar un fallo solo en el socket emisor, manteniendo el transporte activo.
            Field campo = RedRodada.class.getDeclaredField("socketEnvio");
            campo.setAccessible(true);
            ((DatagramSocket) campo.get(red)).close();
            red.enviarVoz(new byte[]{1}, FormatoPaquete.Canal.GENERAL,
                    InetAddress.getByName("127.0.0.1"), PUERTO_B);
            assertNotNull(errores.poll(1, TimeUnit.SECONDS));
            red.enviarVoz(new byte[]{2}, FormatoPaquete.Canal.GENERAL,
                    InetAddress.getByName("127.0.0.1"), PUERTO_B);
            red.detener();
            assertNull(errores.poll(200, TimeUnit.MILLISECONDS));
        } finally {
            red.detener();
        }
    }

    @Test
    public void emisorConIpExplicitaConservaLaRecepcion() throws Exception {
        RedRodada red = new RedRodada(ID_RODADA, 4, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override public void onTramaVozLista(int id, FormatoPaquete.Canal canal, byte[] datos) {
                recibidosEnB.offer(datos);
            }
            @Override public void onPaqueteControl(FormatoPaquete paquete) {}
        }, 45511);
        InetAddress local = InetAddress.getByName("127.0.0.1");
        try {
            red.iniciar(null, local);
            // El pulso de reproducción entrega las 3 tramas solas (no solo la primera),
            // así que hay que vaciarlas todas antes de mandar el siguiente lote.
            for (int i = 0; i < 3; i++) red.enviarVoz(new byte[]{7}, FormatoPaquete.Canal.GENERAL, local, PUERTO_B);
            for (int i = 0; i < 3; i++) assertArrayEquals(new byte[]{7}, recibidosEnB.poll(1, TimeUnit.SECONDS));
            for (int i = 0; i < 3; i++) redB.enviarVoz(new byte[]{8}, FormatoPaquete.Canal.GENERAL, local, 45511);
            for (int i = 0; i < 3; i++) assertArrayEquals(new byte[]{8}, recibidosEnB.poll(1, TimeUnit.SECONDS));
        } finally {
            red.detener();
        }
    }

    @Test
    public void vinculaSocketsAWifiSinCambiarLaRedDelProceso() throws Exception {
        comprobarEnvioPorWifi(false);
    }

    @Test
    public void broadcastLocalConPermisoLlegaAOtroSocketDelMismoTelefono() throws Exception {
        comprobarEnvioPorWifi(true);
    }

    private void comprobarEnvioPorWifi(boolean broadcast) throws Exception {
        ConnectivityManager conectividad = InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getSystemService(ConnectivityManager.class);
        Network wifi = null;
        for (Network red : conectividad.getAllNetworks()) {
            NetworkCapabilities capacidades = conectividad.getNetworkCapabilities(red);
            if (capacidades != null && capacidades.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                wifi = red;
                break;
            }
        }
        org.junit.Assume.assumeNotNull(wifi);
        DireccionRed direccion = InterfacesRodada.deEnlace(conectividad.getLinkProperties(wifi));
        org.junit.Assume.assumeNotNull(direccion);
        Network enlaceAnterior = conectividad.getBoundNetworkForProcess();
        BlockingQueue<IOException> errores = new ArrayBlockingQueue<>(10);
        RedRodada red = new RedRodada(ID_RODADA, 4, CLAVE_RODADA, new RedRodada.OyenteRed() {
            @Override public void onTramaVozLista(int id, FormatoPaquete.Canal canal, byte[] datos) {}
            @Override public void onPaqueteControl(FormatoPaquete paquete) {}
            @Override public void onErrorRed(IOException error) { errores.offer(error); }
        }, 45512);
        try {
            red.iniciar(wifi, direccion.local);
            for (int i = 0; i < 3; i++) red.enviarVoz(new byte[]{9}, FormatoPaquete.Canal.GENERAL,
                    broadcast ? direccion.broadcast() : direccion.local, PUERTO_B);
            for (int i = 0; i < 3; i++) assertArrayEquals(new byte[]{9}, recibidosEnB.poll(2, TimeUnit.SECONDS));
            org.junit.Assert.assertEquals(enlaceAnterior, conectividad.getBoundNetworkForProcess());
            assertNull(errores.poll());
        } finally {
            red.detener();
        }
    }
}
