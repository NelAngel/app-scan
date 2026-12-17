# SERVICIOS DIGITALES LYGANE

Aplicación Android nativa para escanear documentos y DNI y convertir imágenes a PDF.
**Todo el procesamiento es local**: la app no declara permiso de Internet.

## Funciones

- **Escáner de documentos** con CameraX: detección de bordes **en vivo** (bordes + Hough, funciona con poco
  contraste, sombras y texto), contorno suavizado, captura manual o **automática**, linterna, flash y vibración.
- **Recorte manual** con cuatro esquinas arrastrables y corrección de **perspectiva**.
- **8 filtros** con miniatura real: Original, Mejorado, Mágico, Texto, Grises, Fotocopia, B/N y Vivo; más
  **brillo y contraste** manuales y rotación. En el recorte, lupa al arrastrar y zona exterior oscurecida.
- **Escanear DNI** con **recuadro guía**: el marco se pone verde cuando la tarjeta encaja y, si no se detectan los
  bordes, se recorta por el recuadro. Proporción real (85,6 × 54 mm), ambas caras en **una sola hoja A4**.
- **Imágenes a PDF**: selecciona varias fotos de la galería, reordénalas, recórtalas y genera un PDF.
- **Mis documentos**: miniaturas, abrir, compartir, renombrar, eliminar y guardar en `Descargas/SERVICIOS DIGITALES LYGANE`.

## Tecnologías

Kotlin · Jetpack Compose (Material 3) · CameraX · `PdfDocument`/`PdfRenderer` nativos · FileProvider · GitHub Actions.
La detección de bordes (Sobel + transformada de Hough + puntuación de cuadriláteros; respaldo por umbral de Otsu) está escrita en Kotlin puro,
sin OpenCV ni servicios de Google, y tiene pruebas unitarias.

## Estructura

```
app/src/main/java/com/nelangelscanner/app/
├── MainActivity.kt / ScannerViewModel.kt   navegación y estado
├── scan/    Models · QuadFinder (detección) · ImageOps (perspectiva, filtros, E/S)
├── data/    PdfExporter · DocumentStore
└── ui/      Home · Camera · Review · Edit · Documents · Theme · Components
```

## Requisitos

- JDK 17, Gradle 8.9, Android SDK 35 (minSdk 26 / Android 8.0).

## Compilar con GitHub Actions

1. Sube todos los archivos y carpetas de este proyecto a la rama `main`.
2. Abre la pestaña **Actions** → **Build Android APK** → **Run workflow** (también se lanza solo al hacer push).
3. Al terminar, descarga el artefacto `ServiciosDigitalesLygane-debug` y descomprime `app-debug.apk`.

El workflow sube el APK antes de ejecutar las pruebas unitarias, y publica el informe de pruebas como artefacto.

## Privacidad

- Sin permiso de Internet; copias de seguridad de Android desactivadas.
- Las fotos de una sesión viven en la caché de la app y se borran al guardar o descartar.
- Los PDF se guardan en el almacenamiento privado de la app; solo salen del dispositivo si tú los compartes o los exportas.
- No subas documentos sensibles a repositorios GitHub.

## Límites conocidos

- La detección automática funciona mejor con el documento sobre una superficie que contraste; si falla, ajusta las esquinas a mano.
- "Guardar en Descargas" requiere Android 10+ (en versiones anteriores usa Compartir).
- La exportación mantiene las páginas en memoria hasta escribir el PDF: para lotes muy grandes (30+ páginas) conviene dividirlos.
