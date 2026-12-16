# Protocolo de la rodada

Este documento describe lo que viaja por la red entre teléfonos durante una rodada:
la cabecera de cada paquete, el códec de audio, el cifrado y los tipos de mensaje.
No depende de Android: cualquier cliente (por ejemplo uno en Swift para iPhone) puede
implementarlo leyendo solo este archivo, sin mirar el código Java.

## Transporte

- **UDP**, puerto **45454** (`RedRodada.PUERTO_POR_DEFECTO`).
- v0.1: todos los teléfonos se conectan al hotspot local que crea el líder
  (`LocalOnlyHotspot` en Android). No hay servidor central ni internet.
- Los paquetes se envían a la dirección de broadcast de esa red, calculada con
  su prefijo IPv4 real (sin asumir /24), para
  que todos los miembros los reciban sin necesidad de conocerse las IPs entre sí.
- El cliente toma la interfaz y dirección de `LinkProperties` de la red solicitada
  y vincula sus sockets a esa `Network`, sin cambiar la red del proceso completo.
- El líder identifica una única dirección IPv4 nueva después de abrir el hotspot,
  excluyendo interfaces de otras conexiones conocidas. No excluye las redes Wi-Fi
  marcadas `NET_CAPABILITY_LOCAL_NETWORK`: pueden representar el propio hotspot,
  como ocurre en el Samsung A55 probado. Se conserva la exigencia de una única IP
  nueva; no se elige por un nombre fijo de interfaz. La API pública de LocalOnlyHotspot
  no entrega el nombre de la interfaz: si no aparece una candidata única en 10 s,
  se informa el error en lugar de elegir una interfaz arbitraria. Un hotspot ya
  abierto por otra aplicación puede requerir cerrarlo antes de crear la rodada.
- La recepción escucha en el puerto 45454 con dirección wildcard para aceptar
  broadcast. El envío usa otro socket ligado a la IPv4 seleccionada, con puerto
  de origen efímero; las respuestas siguen dirigidas al puerto 45454.
- Android requiere `CHANGE_NETWORK_STATE` para solicitar la conexión. Con target
  SDK 37 también se declara y solicita `ACCESS_LOCAL_NETWORK` en Android 17+;
  denegar este permiso puede producir `EPERM` en UDP local.
- Un fallo de envío/recepción o la pérdida de Wi-Fi detiene la sesión e informa
  en pantalla y notificación. El detalle técnico queda en Logcat, sin clave ni QR.

## Cabecera del paquete (23 bytes, antes de cifrar)

Todos los campos van en orden de bytes *big-endian* (el que usa `java.nio.ByteBuffer`
por defecto).

| Campo             | Tipo        | Bytes | Descripción                                   |
|-------------------|-------------|-------|------------------------------------------------|
| `idRodada`        | int32       | 4     | Identifica la rodada; lo genera el líder       |
| `idEmisor`        | int32       | 4     | Identifica a quien envía (aleatorio por sesión)|
| `numeroSecuencia` | int32       | 4     | Correlativo por emisor, empieza en 0; comparte el mismo contador la voz y el control |
| `marcaTiempoMs`   | int64       | 8     | `System.currentTimeMillis()` al enviar          |
| `tipo`            | uint8       | 1     | `0` = VOZ, `1` = ALERTA, `2` = CONTROL          |
| `canal`           | uint8       | 1     | `0` = GENERAL, `1` = STAFF (ver "Roles y canal de staff") |
| `ttl`             | uint8       | 1     | Saltos restantes (para el reenvío de v0.2)      |
| `payload`         | bytes       | resto | El contenido según `tipo` (ver abajo)           |

El payload de un paquete `VOZ` es una trama Opus ya codificada (ver más abajo).
El de un paquete `CONTROL` son los mensajes de métricas o la confirmación de una
alerta (ver "Mensajes de control y métricas" y "Alertas de un toque" más abajo).
El de un paquete `ALERTA` es un solo byte: el índice de `Alerta.values()`
(`0` SE_QUEDO_UNA_MOTO, `1` PARE, `2` BACHE, `3` GASOLINA, `4` VIA_LIBRE).

## Cifrado

Cada paquete completo (cabecera + payload) se cifra con **AES-256-GCM**:

1. La clave AES sale de aplicar **SHA-256** a la "clave de la rodada" (un UUID
   de texto que el líder genera al crear la rodada y que viaja en el QR).
2. Se genera un **IV aleatorio de 12 bytes** por paquete.
3. El paquete cifrado que se envía por UDP es: `IV (12 bytes) + texto cifrado + tag GCM (16 bytes)`.
4. Quien recibe deriva la misma clave (tiene la misma clave de rodada), separa
   el IV de los primeros 12 bytes, y descifra el resto. Si la clave no coincide
   o los datos están corruptos, GCM falla la verificación y el paquete se descarta
   en silencio (se asume que es de otra rodada).

No hay intercambio de claves por red: la clave de rodada viaja únicamente dentro
del QR/código que se comparte de forma local (ver más abajo).

## Códec de audio

- **Opus** en modo `OPUS_APPLICATION_VOIP`, banda ancha.
- Frecuencia de muestreo: **16000 Hz**, mono.
- Tramas de **20 ms** (320 muestras por trama).
- Bitrate objetivo: **16 kbps**.
- FEC (forward error correction) activado, con 10% de pérdida de paquetes asumida.
- Cuando no hay nada que decodificar (paquete perdido), se llama a `opus_decode`
  con el puntero de datos en `NULL`: Opus aplica su propio PLC (ocultamiento de
  pérdida de paquetes) en vez de producir silencio abrupto.

## VAD (detección de voz)

Antes de codificar, cada trama de PCM pasa por un detector de energía RMS
(`DetectorVoz`, umbral fijo en el código). Si no hay voz, **no se genera ningún
paquete Opus ni se envía nada por la red** — el silencio no consume ancho de
banda. Esto es una simplificación intencional del VAD de WebRTC que se menciona
en el documento de diseño original; se puede reemplazar más adelante sin tocar
el protocolo de red, porque el criterio de "hay voz o no" nunca viaja por la red.

## Orden de entrega y pérdida (búfer de jitter)

Cada receptor mantiene un búfer de jitter por `idEmisor` (`BuferJitter`):

- Guarda las tramas que llegan indexadas por `numeroSecuencia`.
- No entrega nada hasta acumular 3 tramas (~60 ms de margen).
- Entrega siempre la de secuencia más baja primero, aunque hayan llegado
  desordenadas.
- Si una trama llega con secuencia menor a la última ya entregada, se descarta
  como duplicada o tardía.

Las tramas de **voz** no llevan confirmación ni reintento: si se pierden, se
quedan perdidas (Opus FEC/PLC compensa parte de eso). Las **alertas** sí
llevan confirmación y reintentos (ver "Alertas de un toque").

## Roles y canal de staff

Al crear o unirse a la rodada, cada persona elige un rol (`network.Rol`):
Rodador, Copiloto, Líder de ruta, Correcaminos o Barredor. El rol decide el
`canal` con el que esa persona marca **todos** sus paquetes de voz durante la
sesión (no cambia paquete a paquete):

| Rol          | Canal   |
|--------------|---------|
| Rodador      | GENERAL |
| Copiloto     | GENERAL |
| Líder de ruta | STAFF  |
| Correcaminos | STAFF   |
| Barredor     | STAFF   |

Quien recibe decide la atenuación localmente, sin que viaje nada extra por la
red: si una trama `VOZ` llega marcada `STAFF`, se recuerda el momento (ver
`DetectorActividadStaff`) y, mientras hayan pasado menos de 800 ms desde la
última trama de staff, las tramas `GENERAL` de **otros** emisores se reproducen
con el volumen del `AudioTrack` bajado (25% en vez de 100%). Las tramas STAFF
nunca se atenúan entre sí.

## Alertas de un toque

Un paquete `ALERTA` (ver cabecera arriba) no tiene confirmación propia a nivel
de cabecera: la confirmación viaja como un `CONTROL` aparte, con su propio
subtipo (byte `10`, para no chocar con los subtipos 0-2 de ping/pong/ubicación):

| Campo                    | Tipo  | Bytes |
|--------------------------|-------|-------|
| subtipo (`10`)           | uint8 | 1     |
| `idEmisorOriginal`       | int32 | 4     |
| `numeroSecuenciaOriginal`| int32 | 4     |

Cada alerta válida se confirma, incluso si es una retransmisión. Se identifica por
`idEmisor` + `numeroSecuencia`; las últimas 2048 alertas recibidas por sesión se
recuerdan para anunciar cada una una sola vez. Una alerta o ACK atrasado no se
descarta por haber recibido antes un paquete de voz o métricas con mayor secuencia.
El ACK confirma recepción, **no que la voz haya podido reproducirse**.

Al enviar se fija una copia de los participantes con ping/pong confirmado en los
últimos 15 s. Se registra la alerta pendiente **antes** del primer datagrama.
Cada ID esperado debe enviar su propio ACK; respuestas repetidas, ajenas o de
participantes fuera de esa copia no aumentan el contador. Una desconexión posterior
no elimina al participante pendiente, y alguien que entra después no amplía el grupo.

Se realizan como máximo **3 envíos en total**, separados por 400 ms, con la misma
secuencia. A los 1200 ms se cierra la espera si no se confirmó todo. Los receptores
vuelven a enviar ACK en cada repetición, sin repetir la voz. El panel muestra el
resultado del aviso más reciente: recibidos/esperados, esperando o plazo agotado.
Con cero participantes conocidos se envía, pero nunca se declara entrega confirmada.
El formato del paquete y del ACK se mantiene; actualizar todos los teléfonos para
que también los receptores contesten a las retransmisiones.

Verificación: 45 pruebas unitarias aprobadas, con ACK inmediato/perdido/duplicado,
grupos de varios participantes, caducidad y cierre de sesión. En el emulador pasaron
5 pruebas UDP, incluida la entrega de alertas repetidas y ACK atrasados después de
un control más reciente; otras 2 se omitieron al no haber una Wi-Fi cliente activa.
La entrega de alertas entre teléfonos fue confirmada por el usuario anteriormente;
la nueva contabilidad por participante queda pendiente de repetir en un grupo real.

## Mensajes de control y métricas

Van con `tipo = CONTROL`. El primer byte del payload dice cuál de los tres es
(`PaqueteControl.Subtipo`); el resto depende del subtipo. Todos los campos
numéricos van big-endian, igual que la cabecera.

| Subtipo (byte 0) | Resto del payload                                   | Bytes totales |
|------------------|------------------------------------------------------|---------------|
| `0` PING         | `marcaTiempoEnvio` (int64)                            | 9             |
| `1` PONG         | `idEmisorOriginal` (int32) + `marcaTiempoOriginal` (int64) | 13       |
| `2` UBICACION    | `latitud` (float64) + `longitud` (float64)            | 17            |

Cada 5 segundos, cada teléfono:

1. Manda un `PING` por broadcast con su hora actual.
2. Si tiene ubicación, manda `UBICACION` con su latitud/longitud.
3. Escribe una fila de métricas por cada emisor que conoce (ver abajo).

Quien recibe un `PING` contesta de inmediato con un `PONG`, repitiendo en
`idEmisorOriginal` el `idEmisor` de la cabecera del `PING` (quién lo mandó) y en
`marcaTiempoOriginal` la hora que venía en el `PING`. El `PONG` también se manda
por broadcast —no hay forma de responder solo a quien preguntó—, así que cada
teléfono descarta los `PONG` cuyo `idEmisorOriginal` no sea el suyo propio (si no,
con tres o más teléfonos, cualquiera podría leer un tiempo que no le corresponde).
Quien reconoce el `PONG` como propio comprueba además que corresponde a un ping
pendiente de los últimos 15 s. El instante de envío local se conserva con reloj
monotónico y se calcula RTT/2 con ese reloj; la marca del payload sigue siendo
la hora de pared para mantener el formato existente. Se ignoran respuestas
repetidas o anteriores a la última aceptada de cada emisor.

La pantalla cuenta teléfonos con ida y vuelta confirmada en los últimos 15 s;
el estado caduca en el siguiente ciclo de 5 s. Un socket abierto o un casco
conectado no confirma el intercambio de red. Este estado prueba transporte,
no calidad de voz ni latencia boca a oído. El estado del casco se muestra aparte.

Las filas de métricas se escriben en un CSV en el almacenamiento propio de la
app (no pide permiso), una por emisor conocido cada 5 segundos:

```
marca_tiempo_ms,id_emisor,perdida_porcentaje,latencia_ms,distancia_metros,bateria_porcentaje
```

- `perdida_porcentaje`: huecos en `numeroSecuencia` de ese emisor (voz + control
  cuentan juntos, por eso comparten el mismo contador).
- `latencia_ms`: la última medida por `PING`/`PONG`; vacío si todavía no hay ninguna.
- `distancia_metros`: Haversine entre la última ubicación propia y la del emisor;
  vacío si a alguno de los dos le falta el GPS.
- `bateria_porcentaje`: la del teléfono que escribe el archivo, no la del emisor.

Si todavía no hay ningún compañero conectado, igual se escribe una fila con
`id_emisor = -1` y el resto vacío, solo para no perder el dato de batería.

## El código/QR de la rodada

Lo que el líder comparte (como texto o como código QR) es la salida de
`CodigoRodada.aTexto()`: un string en Base64 que, al decodificarlo, contiene
estos cuatro campos separados por `|`:

```
idRodada|ssid|contraseña|claveRodada
```

- `ssid` y `contraseña` son las credenciales del hotspot Wi-Fi del líder
  (sin ellas, nadie más puede conectarse a esa red local).
- `claveRodada` es el secreto del que sale la clave AES de cifrado (ver arriba).
- `idRodada` identifica la sesión para que paquetes de otra rodada en el mismo
  rango de IP (por ejemplo, otro grupo rodando cerca) se descarten incluso si
  por error compartieran la misma clave.

## Qué falta (no es parte de este documento todavía)

- Reenvío multisalto moto a moto (v0.2): el campo `ttl` ya existe en la
  cabecera para soportarlo, pero el reenvío en sí no está implementado.
- Confirmar entrega UDP por broadcast entre dos teléfonos reales conectados al
  mismo hotspot. Las pruebas en localhost no la demuestran. El `EPERM` observado
  antes en el emulador no se puede atribuir solo a su red virtual: faltaba también
  el permiso de red local de Android 17.
- Revisar la medición de pérdida cuando una persona se une tarde y controlar el
  crecimiento/latencia de las colas de reproducción de voz.

### Reordenamiento de paquetes (16 de diciembre de 2026)

- La recepción ya no descarta una trama de voz porque llegó después un paquete
  con una secuencia mayor. Los paquetes de control también se procesan fuera de
  orden; cada tipo aplica su propia correlación o deduplicación.
- El búfer de jitter registra las secuencias de control y alertas conocidas para
  no interpretarlas como tramas de voz perdidas ni enviar PLC por ellas.
- La métrica cuenta secuencias únicas y corrige pérdidas cuando el paquete llega
  tarde dentro de una ventana de 512 secuencias.
- Se añadieron pruebas para llegada desordenada, duplicados, desbordamiento del
  contador y controles intercalados con audio. Las pruebas unitarias dirigidas
  pasaron; la prueba instrumentada en Android queda pendiente de ejecutarse en
  Gradle y de repetirse entre teléfonos reales.
- Se incorporó Copiloto al selector de rol del MVP, usando el canal GENERAL.

## Comprobación en dos teléfonos

1. Instalar el mismo APK en ambos, conceder los permisos solicitados y desactivar
   datos móviles. Mantener Wi-Fi y Bluetooth encendidos; hacer la prueba en parado.
2. Crear una rodada en A, escanear su QR en B y aceptar la conexión Wi-Fi del sistema.
3. En no más de unos 10 s desde la unión, ambos deben mostrar
   «Comunicación de ida y vuelta confirmada: 1». Es independiente de conectar cascos.
4. Si solo uno lo muestra, hay comunicación asimétrica. Si ninguno lo muestra,
   aunque no haya errores de envío, la entrega aún no está comprobada. Guardar el
   modelo/Android de ambos y los logs `ServicioRodada`/`RedRodada` sin compartir el QR.
5. Conectar los cascos y verificar que su estado cambia por separado. La calidad
   de voz queda pendiente de las correcciones de audio de la auditoría.
6. Desconectar B del hotspot: B debe informar la pérdida de red; A debe perder la
   confirmación en aproximadamente 15–20 s. Volver a unir B y comprobar ambos estados.
7. Invertir líder/cliente y repetir. Con un tercer teléfono comprobar que B y C
   también se confirman entre sí: el aislamiento de clientes del hotspot puede
   permitir hablar con A y bloquear la comunicación entre los invitados.

### Verificación automatizada de este bloque (15 de diciembre de 2026)

- 38 pruebas unitarias aprobadas: incluye selección de interfaz, prefijos distintos
  de /24, ambigüedad y caducidad/correlación de ping/pong.
- 12 pruebas instrumentadas aprobadas en el emulador Android 17 (API 37), instalando
  los APK de depuración y pruebas con permisos concedidos (`adb install -r -g`).
  Incluyen sockets vinculados a Wi-Fi sin vincular el proceso, fallo de envío
  notificado una sola vez y broadcast recibido por otro socket del mismo emulador.
- APK de depuración generado. No se ha demostrado aún la entrega entre dos
  dispositivos ni el recorrido completo de voz por los cascos.
- La última ejecución documentada de `lintDebug` detectó `MissingPermission` en
  `BucleAudioCasco.ejecutarBucle` y `CapturadorVoz.ejecutarCaptura`, además de
  `NamespaceTypo` en `res/xml/file_paths.xml`. La declaración de namespace se
  corrigió el 16 de diciembre; falta volver a ejecutar `lintDebug` para confirmar
  y atender los hallazgos restantes.

### Corrección verificada en Samsung A55

- Reproducido el error «No se pudo identificar la red del hotspot» con Wi-Fi cliente
  desactivado. El registro mostraba una IP nueva en `swlan0`, pero el filtro la
  descartaba porque Android también publicaba esa interfaz como una `Network`.
- El filtro reconoce ahora las redes Wi-Fi con `NET_CAPABILITY_LOCAL_NETWORK`
  (Android 15+, o Android 14 con extensión U 12+). Esta capacidad distingue redes
  donde el dispositivo anuncia direcciones, como un hotspot, de conexiones cliente;
  una Wi-Fi sin internet no basta para considerarla hotspot. Véase la
  [documentación de Android](https://developer.android.com/reference/android/net/NetworkCapabilities#NET_CAPABILITY_LOCAL_NETWORK).
- La prueba optativa `HotspotRodadaTest`, con `probarHotspot=true` y
  `probarPantalla=true`, pasó en el A55 (API 37): creación desde el botón, código QR
  disponible y sesión conservada durante otros seis segundos. Desactiva Wi-Fi
  cliente para la prueba y restaura su estado al terminar. No imprime credenciales.
- Los controles esperan a que el servicio esté vinculado, evitando un error de red
  engañoso si se intenta crear la rodada durante el inicio de la actividad.
- Verificación posterior: 38 pruebas unitarias y 13 instrumentadas aprobadas en el
  emulador; la prueba de hotspot se omite allí por ser optativa. La prueba del A55
  pasó por separado. Esto todavía no confirma entrega entre dos teléfonos ni audio
  entre cascos.

### Verificación de anuncios de voz

- El manifiesto declara la consulta `android.intent.action.TTS_SERVICE`. El anuncio
  espera la inicialización del motor y comprueba la disponibilidad del español;
  los errores y la finalización quedan registrados en `AnunciadorVoz`.
- Con casco SCO/BLE seleccionado se usa el canal de llamada; sin casco se usa
  multimedia para poder escuchar las alertas en el teléfono o emulador.
- La prueba optativa `AnunciadorVozTest` (`probarVoz=true`) completó la reproducción
  de «Bache» en ambos emuladores. Comprueba la finalización reportada por el motor,
  no la percepción del sonido ni la entrega por red. Requiere voz española instalada.
