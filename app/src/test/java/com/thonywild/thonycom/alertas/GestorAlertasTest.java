package com.thonywild.thonycom.alertas;

import com.thonywild.thonycom.network.FormatoPaquete;
import org.junit.After;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import static org.junit.Assert.*;

public class GestorAlertasTest {
    private final ScheduledExecutorService ejecutor = Executors.newSingleThreadScheduledExecutor();
    private final BlockingQueue<EstadoEnvioAlerta> estados = new LinkedBlockingQueue<>();
    private final Set<Integer> participantes = new HashSet<>();
    private final AtomicInteger envios = new AtomicInteger();
    private final AtomicInteger acks = new AtomicInteger();
    private final AtomicInteger anuncios = new AtomicInteger();
    private final AtomicInteger avisos = new AtomicInteger();
    private IntConsumer alEnviar = secuencia -> {};
    private final GestorAlertas gestor = new GestorAlertas(new GestorAlertas.Transporte() {
        private int siguiente;
        public int reservarSecuencia() { return siguiente++; }
        public void enviar(byte alerta, int secuencia) { envios.incrementAndGet(); alEnviar.accept(secuencia); }
        public void confirmar(byte[] payload) { acks.incrementAndGet(); }
    }, 1, texto -> anuncios.incrementAndGet(), alerta -> avisos.incrementAndGet(),
            () -> participantes, estados::offer, ejecutor, 100);

    @After public void cerrar() { gestor.detener(); }

    private FormatoPaquete paquete(int emisor, int secuencia, FormatoPaquete.Tipo tipo, byte[] payload) {
        return new FormatoPaquete(1, emisor, secuencia, 0, tipo, FormatoPaquete.Canal.GENERAL, 1, payload);
    }
    private void confirmar(int emisor, int destino, int secuencia) {
        gestor.onPaquete(paquete(emisor, 99, FormatoPaquete.Tipo.CONTROL,
                ConfirmacionAlerta.serializar(destino, secuencia)));
    }
    private EstadoEnvioAlerta siguiente() throws Exception {
        EstadoEnvioAlerta estado = estados.poll(2, TimeUnit.SECONDS);
        assertNotNull("Falta actualización del envío", estado);
        return estado;
    }
    private EstadoEnvioAlerta finalizado() throws Exception {
        EstadoEnvioAlerta estado;
        do { estado = siguiente(); } while (!estado.terminado);
        return estado;
    }
    private void drenar() throws Exception { ejecutor.submit(() -> {}).get(2, TimeUnit.SECONDS); }

    @Test public void esperaTodosEIgnoraConfirmacionesDuplicadasAjenasYDeOtraAlerta() throws Exception {
        participantes.addAll(Set.of(2, 3));
        gestor.enviar(Alerta.BACHE);
        EstadoEnvioAlerta inicial = siguiente();
        assertEquals(2, inicial.total);
        confirmar(2, 1, inicial.secuencia);
        EstadoEnvioAlerta parcial = siguiente();
        assertEquals(1, parcial.recibidos);
        assertFalse(parcial.terminado);
        confirmar(2, 1, inicial.secuencia);
        confirmar(9, 1, inicial.secuencia);
        confirmar(3, 8, inicial.secuencia);
        confirmar(3, 1, inicial.secuencia + 9);
        drenar();
        assertTrue(estados.isEmpty());
        confirmar(3, 1, inicial.secuencia);
        assertTrue(finalizado().confirmadoPorTodos());
    }

    @Test public void noPierdeElAckInmediatoYNoReintentaUnaAlertaCompleta() throws Exception {
        participantes.add(2);
        alEnviar = secuencia -> confirmar(2, 1, secuencia);
        gestor.enviar(Alerta.PARE);
        assertTrue(finalizado().confirmadoPorTodos());
        // Una barrera posterior al plazo del siguiente reintento verifica que se canceló.
        ejecutor.schedule(() -> {}, 150, TimeUnit.MILLISECONDS).get(2, TimeUnit.SECONDS);
        assertEquals(1, envios.get());
    }

    @Test public void unAckPerdidoSeRecuperaSinRepetirLaVoz() throws Exception {
        participantes.add(2);
        alEnviar = secuencia -> { if (envios.get() == 2) confirmar(2, 1, secuencia); };
        gestor.enviar(Alerta.GASOLINA);
        assertTrue(finalizado().confirmadoPorTodos());
        assertEquals(2, envios.get());
        // En recepción, la misma alerta requiere un segundo ACK, pero no otro anuncio.
        FormatoPaquete alerta = paquete(2, 8, FormatoPaquete.Tipo.ALERTA, new byte[]{2});
        gestor.onPaquete(alerta);
        gestor.onPaquete(alerta);
        gestor.onPaquete(paquete(3, 8, FormatoPaquete.Tipo.ALERTA, new byte[]{2}));
        drenar();
        assertEquals(3, acks.get());
        assertEquals(2, anuncios.get());
        assertEquals(2, avisos.get());
    }

    @Test public void desconectarUnParticipanteNoConvierteUnaEntregaParcialEnCompleta() throws Exception {
        participantes.addAll(Set.of(2, 3));
        gestor.enviar(Alerta.BACHE);
        EstadoEnvioAlerta inicial = siguiente();
        participantes.clear();
        confirmar(2, 1, inicial.secuencia);
        EstadoEnvioAlerta fin = finalizado();
        assertEquals(1, fin.recibidos);
        assertEquals(2, fin.total);
        assertFalse(fin.confirmadoPorTodos());
        assertEquals(3, envios.get());
    }

    @Test public void sinParticipantesNuncaAnunciaExitoNiIncorporaUnRecienLlegado() throws Exception {
        gestor.enviar(Alerta.VIA_LIBRE);
        EstadoEnvioAlerta inicial = siguiente();
        participantes.add(2);
        confirmar(2, 1, inicial.secuencia);
        EstadoEnvioAlerta fin = finalizado();
        assertEquals(0, fin.total);
        assertFalse(fin.confirmadoPorTodos());
        assertEquals(3, envios.get());
    }

    @Test public void alertasInvalidasNoSeConfirmanYDetenerCancelaReintentos() throws Exception {
        gestor.onPaquete(paquete(2, 1, FormatoPaquete.Tipo.ALERTA, new byte[]{99}));
        gestor.onPaquete(paquete(2, 2, FormatoPaquete.Tipo.ALERTA, new byte[0]));
        drenar();
        assertEquals(0, acks.get());
        participantes.add(2);
        gestor.enviar(Alerta.PARE);
        siguiente();
        drenar();
        gestor.detener();
        assertTrue(ejecutor.awaitTermination(2, TimeUnit.SECONDS));
        gestor.enviar(Alerta.BACHE);
        assertEquals(1, envios.get());
        assertEquals(0, anuncios.get());
    }
}
