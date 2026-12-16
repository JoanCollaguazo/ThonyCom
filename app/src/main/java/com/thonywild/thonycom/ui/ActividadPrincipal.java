package com.thonywild.thonycom.ui;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.thonywild.thonycom.R;
import com.thonywild.thonycom.alertas.Alerta;
import com.thonywild.thonycom.network.Rol;
import com.thonywild.thonycom.service.OyenteSesion;
import com.thonywild.thonycom.service.ServicioRodada;

public class ActividadPrincipal extends AppCompatActivity {

    private boolean bucleActivo;
    private boolean rodadaActiva;
    private boolean pruebaVisible;
    private boolean unionVisible;
    private boolean enlaceSolicitado;
    private boolean permisosParaRodada;
    private boolean escaneoActivo;
    private int idEscaneo;
    private final ExecutorService ejecutorQr = Executors.newSingleThreadExecutor();
    private Preview previsualizacion;
    private ImageAnalysis analisisImagen;
    private ActivityResultLauncher<String[]> lanzadorPermisos;
    private ActivityResultLauncher<String> lanzadorPermisoCamara;
    private Runnable accionPendienteTrasPermisos;
    private ServicioRodada servicio;
    private ProcessCameraProvider proveedorCamara;
    private AnalizadorQr analizadorQr;

    private TextView textoEstado;
    private TextView textoEstadoRodada;
    private TextView textoCodigo;
    private View puntoRodada;
    private View panelUnion;
    private View panelCompartir;
    private View panelPrueba;
    private Button botonIniciar;
    private Button botonCrearRodada;
    private Button botonMostrarUnion;
    private Button botonUnirseRodada;
    private Button botonFinalizarRodada;
    private Button botonEscanearQr;
    private EditText campoCodigo;
    private ImageView imagenQr;
    private ImageView indicadorPrueba;
    private PreviewView vistaCamara;
    private View panelEscaneo;
    private TextView textoEscaneo;
    private View panelRol;
    private Spinner spinnerRol;
    private View panelAlertas;

    private final OyenteSesion oyenteInterfaz = new OyenteSesion() {
        @Override
        public void onEstadoAlerta(String mensaje, boolean confirmado) {
            runOnUiThread(() -> {
                TextView estado = findViewById(R.id.texto_estado_alerta);
                estado.setText(mensaje);
                estado.setTextColor(ContextCompat.getColor(ActividadPrincipal.this,
                        confirmado ? R.color.estado_conectado : R.color.acento));
                estado.setVisibility(View.VISIBLE);
            });
        }

        @Override
        public void onCodigoListo(String codigoTexto, Bitmap qr) {
            runOnUiThread(() -> {
                textoCodigo.setText(codigoTexto);
                if (qr != null) {
                    imagenQr.setImageBitmap(qr);
                    panelCompartir.setVisibility(View.VISIBLE);
                }
            });
        }

        @Override
        public void onEstadoConexion(int companerosConfirmados, boolean cascoConectado) {
            runOnUiThread(() -> {
                rodadaActiva = true;
                String red = companerosConfirmados == 0 ? getString(R.string.estado_red_sin_confirmar)
                        : getString(R.string.estado_red_confirmada, companerosConfirmados);
                mostrarEstadoRodada(red + "\n" + getString(cascoConectado
                                ? R.string.estado_casco_conectado : R.string.estado_casco_esperando),
                        companerosConfirmados > 0 ? R.color.estado_conectado : R.color.estado_espera);
                actualizarControles();
            });
        }

        @Override
        public void onError(String mensaje) {
            runOnUiThread(() -> {
                rodadaActiva = false;
                bucleActivo = false;
                restablecerPantalla();
                mostrarEstadoRodada(mensaje, R.color.estado_espera);
            });
        }
    };

    private final ServiceConnection conexionServicio = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName nombre, IBinder binder) {
            servicio = ((ServicioRodada.EnlaceLocal) binder).obtenerServicio();
            bucleActivo = servicio.estaBucleSolicitado();
            rodadaActiva = servicio.estaRodadaSolicitada();
            if (rodadaActiva) {
                mostrarEstadoRodada(getString(R.string.estado_rodada_esperando), R.color.estado_espera);
            }
            servicio.vincularOyenteSesion(oyenteInterfaz);
            actualizarControles();
        }

        @Override
        public void onServiceDisconnected(ComponentName nombre) {
            servicio = null;
            bucleActivo = false;
            rodadaActiva = false;
            restablecerPantalla();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bordes = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(bordes.left, bordes.top, bordes.right, bordes.bottom);
            return insets;
        });

        textoEstado = findViewById(R.id.texto_estado);
        textoEstadoRodada = findViewById(R.id.texto_estado_rodada);
        textoCodigo = findViewById(R.id.texto_codigo);
        puntoRodada = findViewById(R.id.punto_rodada);
        panelUnion = findViewById(R.id.panel_union);
        panelCompartir = findViewById(R.id.panel_compartir);
        panelPrueba = findViewById(R.id.panel_prueba);
        botonIniciar = findViewById(R.id.boton_iniciar);
        botonCrearRodada = findViewById(R.id.boton_crear_rodada);
        botonMostrarUnion = findViewById(R.id.boton_mostrar_union);
        botonUnirseRodada = findViewById(R.id.boton_unirse_rodada);
        botonFinalizarRodada = findViewById(R.id.boton_finalizar_rodada);
        botonEscanearQr = findViewById(R.id.boton_escanear_qr);
        campoCodigo = findViewById(R.id.campo_codigo);
        imagenQr = findViewById(R.id.imagen_qr);
        indicadorPrueba = findViewById(R.id.indicador_prueba);
        vistaCamara = findViewById(R.id.vista_camara);
        panelEscaneo = findViewById(R.id.panel_escaneo);
        textoEscaneo = findViewById(R.id.texto_escaneo);
        panelRol = findViewById(R.id.panel_rol);
        spinnerRol = findViewById(R.id.spinner_rol);
        panelAlertas = findViewById(R.id.panel_alertas);
        vistaCamara.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);

        pruebaVisible = savedInstanceState != null && savedInstanceState.getBoolean("pruebaVisible");
        unionVisible = savedInstanceState != null && savedInstanceState.getBoolean("unionVisible");
        actualizarControles();

        lanzadorPermisos = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), resultados -> {
                    if (tienePermisosNecesarios(permisosParaRodada)) {
                        Runnable accion = accionPendienteTrasPermisos;
                        accionPendienteTrasPermisos = null;
                        if (accion != null) accion.run();
                    } else {
                        accionPendienteTrasPermisos = null;
                        if (permisosParaRodada) {
                            mostrarEstadoRodada(getString(R.string.permisos_faltantes), R.color.estado_espera);
                        } else {
                            textoEstado.setText(R.string.permisos_faltantes);
                        }
                    }
                });

        lanzadorPermisoCamara = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), concedido -> {
                    if (concedido) {
                        iniciarEscaneo();
                    } else {
                        Toast.makeText(this, R.string.permiso_camara_denegado, Toast.LENGTH_SHORT).show();
                    }
                });

        findViewById(R.id.cabecera_prueba).setOnClickListener(v -> {
            pruebaVisible = !pruebaVisible;
            actualizarControles();
        });
        botonMostrarUnion.setOnClickListener(v -> {
            unionVisible = !unionVisible;
            detenerEscaneo();
            actualizarControles();
            if (unionVisible) campoCodigo.requestFocus();
        });
        botonIniciar.setOnClickListener(v -> {
            if (bucleActivo) detenerBucleLocal();
            else pedirPermisosYEjecutar(false, this::arrancarBucleLocal);
        });
        botonCrearRodada.setOnClickListener(v -> pedirPermisosYEjecutar(true, this::crearRodada));
        botonUnirseRodada.setOnClickListener(v -> {
            if (campoCodigo.getText().toString().trim().isEmpty()) {
                campoCodigo.setError(getString(R.string.error_codigo_invalido));
                return;
            }
            pedirPermisosYEjecutar(true, this::unirseARodada);
        });
        botonFinalizarRodada.setOnClickListener(v -> finalizarRodada());
        findViewById(R.id.boton_copiar_codigo).setOnClickListener(v -> copiarCodigo());
        botonEscanearQr.setOnClickListener(v -> alternarEscaneo());
        findViewById(R.id.boton_compartir_app).setOnClickListener(v -> CompartirApp.compartir(this));
        configurarOpcionInteractiva(findViewById(R.id.boton_compartir_app));
        configurarOpcionInteractiva(findViewById(R.id.cabecera_prueba));

        findViewById(R.id.boton_alerta_moto).setOnClickListener(v -> enviarAlerta(Alerta.SE_QUEDO_UNA_MOTO));
        findViewById(R.id.boton_alerta_pare).setOnClickListener(v -> enviarAlerta(Alerta.PARE));
        findViewById(R.id.boton_alerta_bache).setOnClickListener(v -> enviarAlerta(Alerta.BACHE));
        findViewById(R.id.boton_alerta_gasolina).setOnClickListener(v -> enviarAlerta(Alerta.GASOLINA));
        findViewById(R.id.boton_alerta_via_libre).setOnClickListener(v -> enviarAlerta(Alerta.VIA_LIBRE));
    }

    private void enviarAlerta(Alerta alerta) {
        if (servicio != null) {
            servicio.enviarAlerta(alerta);
        }
    }

    private Rol rolSeleccionado() {
        int posicion = spinnerRol.getSelectedItemPosition();
        Rol[] roles = Rol.values();
        return posicion >= 0 && posicion < roles.length ? roles[posicion] : Rol.RODADOR;
    }

    @Override
    protected void onStart() {
        super.onStart();
        enlaceSolicitado = bindService(new Intent(this, ServicioRodada.class),
                conexionServicio, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        detenerEscaneo();
        if (servicio != null) servicio.vincularOyenteSesion(null);
        if (enlaceSolicitado) {
            unbindService(conexionServicio);
            enlaceSolicitado = false;
        }
        servicio = null;
        actualizarControles();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        ejecutorQr.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putBoolean("pruebaVisible", pruebaVisible);
        estado.putBoolean("unionVisible", unionVisible);
    }

    private boolean tienePermisosNecesarios(boolean paraRodada) {
        return permitido(Manifest.permission.RECORD_AUDIO)
                && permitido(Manifest.permission.BLUETOOTH_CONNECT)
                && (!paraRodada || permitido(Build.VERSION.SDK_INT >= 33
                    ? Manifest.permission.NEARBY_WIFI_DEVICES : Manifest.permission.ACCESS_FINE_LOCATION))
                && (!paraRodada || Build.VERSION.SDK_INT < 37
                    || permitido(Manifest.permission.ACCESS_LOCAL_NETWORK));
    }

    private boolean permitido(String permiso) {
        return ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED;
    }

    private void pedirPermisosYEjecutar(boolean paraRodada, Runnable accion) {
        permisosParaRodada = paraRodada;
        List<String> permisos = new ArrayList<>();
        permisos.add(Manifest.permission.RECORD_AUDIO);
        permisos.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (paraRodada) {
            if (Build.VERSION.SDK_INT >= 33) {
                permisos.add(Manifest.permission.NEARBY_WIFI_DEVICES);
            }
            if (Build.VERSION.SDK_INT >= 37) permisos.add(Manifest.permission.ACCESS_LOCAL_NETWORK);
            permisos.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            // Para el hotspot en API < 33 y, siempre, para la distancia GPS de las métricas.
            permisos.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33) permisos.add(Manifest.permission.POST_NOTIFICATIONS);
        permisos.removeIf(this::permitido);
        if (permisos.isEmpty()) {
            accion.run();
        } else {
            accionPendienteTrasPermisos = accion;
            lanzadorPermisos.launch(permisos.toArray(new String[0]));
        }
    }

    private void arrancarBucleLocal() {
        detenerEscaneo();
        ContextCompat.startForegroundService(this, new Intent(this, ServicioRodada.class)
                .setAction(ServicioRodada.ACCION_INICIAR));
        bucleActivo = true;
        actualizarControles();
    }

    private void detenerBucleLocal() {
        startService(new Intent(this, ServicioRodada.class).setAction(ServicioRodada.ACCION_DETENER));
        bucleActivo = false;
        actualizarControles();
    }

    private boolean prepararRodada() {
        detenerEscaneo();
        if (servicio == null) {
            mostrarEstadoRodada(getString(R.string.error_red), R.color.estado_espera);
            return false;
        }
        ContextCompat.startForegroundService(this, new Intent(this, ServicioRodada.class)
                .setAction(ServicioRodada.ACCION_SESION));
        rodadaActiva = true;
        unionVisible = false;
        mostrarEstadoRodada(getString(R.string.estado_rodada_esperando), R.color.estado_espera);
        actualizarControles();
        return true;
    }

    private void crearRodada() {
        if (prepararRodada()) servicio.crearRodada(rolSeleccionado(), null);
    }

    private void unirseARodada() {
        String codigo = campoCodigo.getText().toString().trim();
        InputMethodManager teclado = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        teclado.hideSoftInputFromWindow(campoCodigo.getWindowToken(), 0);
        if (prepararRodada()) servicio.unirseRodada(codigo, rolSeleccionado(), null);
    }

    private void alternarEscaneo() {
        if (escaneoActivo) {
            detenerEscaneo();
        } else if (permitido(Manifest.permission.CAMERA)) {
            iniciarEscaneo();
        } else {
            lanzadorPermisoCamara.launch(Manifest.permission.CAMERA);
        }
    }

    private void iniciarEscaneo() {
        if (rodadaActiva || bucleActivo || isFinishing()) return;
        unionVisible = false;
        escaneoActivo = true;
        int solicitud = ++idEscaneo;
        textoEscaneo.setText(R.string.ayuda_escaneo);
        actualizarControles();
        panelEscaneo.post(() -> panelEscaneo.requestRectangleOnScreen(
                new android.graphics.Rect(0, 0, panelEscaneo.getWidth(), panelEscaneo.getHeight()), true));

        ListenableFuture<ProcessCameraProvider> futuro = ProcessCameraProvider.getInstance(this);
        futuro.addListener(() -> {
            if (!escaneoActivo || solicitud != idEscaneo || isFinishing() || isDestroyed()) return;
            try {
                proveedorCamara = futuro.get();
                previsualizacion = new Preview.Builder().build();
                previsualizacion.setSurfaceProvider(vistaCamara.getSurfaceProvider());
                analizadorQr = new AnalizadorQr(new AnalizadorQr.OyenteQr() {
                    @Override
                    public void onQrDetectado(String contenido) {
                        runOnUiThread(() -> {
                            if (!escaneoActivo || solicitud != idEscaneo) return;
                            detenerEscaneo();
                            campoCodigo.setText(contenido);
                            unionVisible = true;
                            actualizarControles();
                            pedirPermisosYEjecutar(true, ActividadPrincipal.this::unirseARodada);
                        });
                    }

                    @Override
                    public void onQrInvalido() {
                        runOnUiThread(() -> {
                            if (escaneoActivo && solicitud == idEscaneo) {
                                textoEscaneo.setText(R.string.qr_invalido);
                            }
                        });
                    }
                });
                analisisImagen = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analisisImagen.setAnalyzer(ejecutorQr, analizadorQr);
                proveedorCamara.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        previsualizacion, analisisImagen);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                informarErrorCamara();
            } catch (ExecutionException | RuntimeException error) {
                informarErrorCamara();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void informarErrorCamara() {
        detenerEscaneo();
        unionVisible = true;
        actualizarControles();
        Toast.makeText(this, R.string.error_camara, Toast.LENGTH_LONG).show();
    }

    private void detenerEscaneo() {
        ++idEscaneo;
        escaneoActivo = false;
        if (analizadorQr != null) {
            analizadorQr.detener();
            analizadorQr = null;
        }
        if (analisisImagen != null) {
            analisisImagen.clearAnalyzer();
        }
        if (proveedorCamara != null) {
            if (previsualizacion != null) proveedorCamara.unbind(previsualizacion);
            if (analisisImagen != null) proveedorCamara.unbind(analisisImagen);
        }
        previsualizacion = null;
        analisisImagen = null;
        actualizarControles();
    }

    private void finalizarRodada() {
        startService(new Intent(this, ServicioRodada.class).setAction(ServicioRodada.ACCION_DETENER));
        rodadaActiva = false;
        bucleActivo = false;
        restablecerPantalla();
    }

    private void restablecerPantalla() {
        findViewById(R.id.texto_estado_alerta).setVisibility(View.GONE);
        detenerEscaneo();
        unionVisible = false;
        textoCodigo.setText("");
        campoCodigo.setText("");
        imagenQr.setImageDrawable(null);
        panelCompartir.setVisibility(View.GONE);
        mostrarEstadoRodada(getString(R.string.estado_rodada_inactiva), R.color.pista);
        actualizarControles();
    }

    private void mostrarEstadoRodada(String texto, int color) {
        textoEstadoRodada.setText(texto);
        puntoRodada.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, color)));
    }

    private void actualizarControles() {
        ViewCompat.setStateDescription(findViewById(R.id.cabecera_prueba),
                getString(pruebaVisible ? R.string.expandido : R.string.contraido));
        panelUnion.setVisibility(unionVisible && !rodadaActiva ? View.VISIBLE : View.GONE);
        botonMostrarUnion.setText(unionVisible ? R.string.cancelar : R.string.unirse_rodada);
        panelEscaneo.setVisibility(escaneoActivo && !rodadaActiva ? View.VISIBLE : View.GONE);
        botonEscanearQr.setText(escaneoActivo ? R.string.cancelar_escaneo : R.string.escanear_qr);
        panelPrueba.setVisibility(pruebaVisible ? View.VISIBLE : View.GONE);
        indicadorPrueba.setRotation(pruebaVisible ? 180 : 0);
        botonCrearRodada.setVisibility(rodadaActiva ? View.GONE : View.VISIBLE);
        botonEscanearQr.setVisibility(rodadaActiva ? View.GONE : View.VISIBLE);
        botonEscanearQr.setEnabled(servicio != null && !bucleActivo);
        botonMostrarUnion.setVisibility(rodadaActiva ? View.GONE : View.VISIBLE);
        botonCrearRodada.setEnabled(servicio != null && !bucleActivo);
        botonMostrarUnion.setEnabled(!bucleActivo);
        botonUnirseRodada.setEnabled(servicio != null && !bucleActivo);
        botonFinalizarRodada.setVisibility(rodadaActiva ? View.VISIBLE : View.GONE);
        panelRol.setVisibility(rodadaActiva ? View.GONE : View.VISIBLE);
        spinnerRol.setEnabled(!bucleActivo);
        panelAlertas.setVisibility(rodadaActiva ? View.VISIBLE : View.GONE);
        botonIniciar.setEnabled(servicio != null && !rodadaActiva);
        botonIniciar.setText(bucleActivo ? R.string.detener_bucle : R.string.iniciar_bucle);
        textoEstado.setText(bucleActivo ? R.string.estado_activo : R.string.estado_inactivo);
    }

    private void configurarOpcionInteractiva(View vista) {
        ViewCompat.setAccessibilityDelegate(vista, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    private void copiarCodigo() {
        String codigo = textoCodigo.getText().toString();
        if (codigo.isEmpty()) return;
        ClipData clip = ClipData.newPlainText(getString(R.string.titulo_rodada), codigo);
        if (Build.VERSION.SDK_INT >= 33) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
        ClipboardManager portapapeles = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        portapapeles.setPrimaryClip(clip);
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, R.string.codigo_copiado, Toast.LENGTH_SHORT).show();
        }
    }
}
