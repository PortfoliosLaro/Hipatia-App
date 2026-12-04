# 04 · Almacenamiento local y lector

- **Estado:** estable
- **Commits:** `44cea9a`, `843850e` (18 nov), `f8c8675`, `358d6be`, `f8c84c1`, `a9b0cc4` (27 nov)

## Objetivo
Leer dentro de Hipatia los libros descargados con una experiencia tipo Kindle y sincronizar el progreso con el club.

## Funcionamiento
- **Almacenamiento** en `filesDir/books/` con parser OEBPS propio, soporte EPUB y PDF y sincronización del progreso con Firestore.
- **Lector inicial** estilo Kindle: métricas de ubicación (Loc), marcadores y citas para el club.
- **Readium 3.4.0** como motor definitivo para EPUB/PDF (con `FragmentActivity` y fuentes locales).
- **Preferencias de lectura**: tipografía, interlineado, márgenes, contraste y botones de **restaurar** valores; preferencias cifradas con Android Keystore.
- **Filtro de luz azul automático**: activado por defecto y compartido entre Opciones generales y las opciones de texto del lector (`ReaderTypographySheet`). Al abrir el lector aplica el filtro nocturno del sistema solo si el dispositivo ya concede `WRITE_SECURE_SETTINGS` (sin declararlo en el manifiesto para no afectar a la seguridad); en caso contrario, superpone un filtro cálido integrado no bloqueante, restaurando/desactivando ambos al salir o pasar a segundo plano.
- **TTS** (lectura en voz alta).

## Archivos clave
`data/storage/*`, `data/reader/ReaderBlueLightFilterController.kt`, `ui/screens/reader/*`, `ReaderSearchSheet.kt`.

## Decisiones y límites
- Los binarios descargados deben terminar siempre en `filesDir/books/` para poder abrirse en la app.
- Los márgenes laterales y el interlineado dependen de las preferencias de Readium; se probó en dispositivo.
