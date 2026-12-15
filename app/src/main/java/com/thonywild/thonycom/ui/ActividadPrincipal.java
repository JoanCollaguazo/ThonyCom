package com.thonywild.thonycom.ui;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;

import com.thonywild.thonycom.R;
import com.thonywild.thonycom.service.ServicioRodada;

public class ActividadPrincipal extends AppCompatActivity {

    private boolean bucleActivo = false;
    private ActivityResultLauncher<String[]> lanzadorPermisos;
    private TextView textoEstado;
    private Button botonIniciar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        textoEstado = findViewById(R.id.texto_estado);
        botonIniciar = findViewById(R.id.boton_iniciar);

        lanzadorPermisos = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                resultados -> {
                    if (resultados.containsValue(false)) {
                        textoEstado.setText(R.string.permisos_faltantes);
                    } else {
                        arrancarBucle();
                    }
                });

        botonIniciar.setOnClickListener(v -> {
            if (bucleActivo) {
                detenerBucle();
            } else {
                pedirPermisosYArrancar();
            }
        });
    }

    private void pedirPermisosYArrancar() {
        List<String> permisos = new ArrayList<>();
        permisos.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permisos.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permisos.add(Manifest.permission.POST_NOTIFICATIONS);
            permisos.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        }
        lanzadorPermisos.launch(permisos.toArray(new String[0]));
    }

    private void arrancarBucle() {
        Intent intent = new Intent(this, ServicioRodada.class);
        intent.setAction(ServicioRodada.ACCION_INICIAR);
        ContextCompat.startForegroundService(this, intent);
        bucleActivo = true;
        textoEstado.setText(R.string.estado_activo);
        botonIniciar.setText(R.string.detener_bucle);
    }

    private void detenerBucle() {
        Intent intent = new Intent(this, ServicioRodada.class);
        intent.setAction(ServicioRodada.ACCION_DETENER);
        startService(intent);
        bucleActivo = false;
        textoEstado.setText(R.string.estado_inactivo);
        botonIniciar.setText(R.string.iniciar_bucle);
    }
}
