# Estilo visual de ThonyCom

## Identidad

ThonyCom es un intercom de ruta. La interfaz utiliza una base grafito, superficies oscuras y un acento ámbar inspirado en el indicador de actividad de la voz. La onda y los círculos de señal identifican la comunicación grupal.

## Colores

| Uso | Color |
| --- | --- |
| Fondo | `#101316` |
| Superficie | `#191E22` |
| Superficie elevada | `#22282D` |
| Bordes | `#30383E` |
| Texto principal | `#F1F3F4` |
| Texto secundario | `#AAB3BA` |
| Acción principal | `#F5B94C` |
| Texto sobre el acento | `#251A07` |
| Conexión activa | `#6CD6A3` |

Los colores y estilos compartidos viven en `app/src/main/res/values`. El tema mantiene la misma identidad con el modo claro u oscuro del dispositivo.

## Componentes

- Tipografía sans serif del sistema, con títulos de 28 sp y secciones de 20 sp.
- Tarjetas con esquinas de 24 dp y bordes sutiles.
- Botones de 52 dp, con una acción principal ámbar y acciones secundarias delineadas.
- Las opciones secundarias se agrupan en una tarjeta de herramientas con separadores, iconos y flechas. Compartir ThonyCom usa una superficie ámbar suave para distinguir la acción.
- El QR de la rodada aparece en un panel oscuro con fondo blanco para facilitar su lectura.
- Iconos lineales simples. Las ilustraciones decorativas no reciben foco de accesibilidad.
- Alertas rápidas en una cuadrícula de tarjetas amplias con icono sobre el texto.
  «Pare» se distingue con coral suave; «Vía libre» ocupa una fila verde completa.
  Las demás mantienen el acento ámbar. Todas conservan su etiqueta textual y efecto
  de pulsación, con altura adaptable al tamaño de letra.
- Estados visibles con texto y un indicador de color. El color nunca comunica el estado por sí solo.
- Cámara con marco ámbar y ayuda textual. El código manual permanece disponible como alternativa. Compartir ThonyCom abre el selector de aplicaciones de Android para enviar la instalación a otro teléfono.

## Interacción

La pantalla principal da prioridad a crear una rodada y escanear el QR del líder. Las herramientas de prueba se muestran al desplegarlas. Las pantallas deben admitir desplazamiento, tamaños de texto ampliados y controles táctiles cómodos. Durante una ruta no se deben exigir interacciones con la pantalla al conducir.
