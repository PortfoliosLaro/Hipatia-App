# Hipatia

**Hipatia** es una aplicación Android de código abierto diseñada para disfrutar de la lectura compartida: gestiona tu club de lectura en tiempo real, organiza tu biblioteca personal y lee libros EPUB y PDF desde un lector integrado.

- **Versión actual:** `0.1.0-beta`
- **Requisitos:** Android 8.1 (API 27) o superior

---

## Qué puedes hacer con Hipatia

- **Club de lectura en tiempo real:** sigue la lectura actual del grupo, comparte tu progreso, publica valoraciones y reseñas, guarda citas destacadas y participa en encuestas para elegir el próximo libro (hasta 2 votos por persona, máximo 1 en propuestas propias).
- **Calendario y recordatorios:** consulta fechas clave y cierres de encuestas sincronizados en el calendario del club, con avisos locales configurables.
- **Biblioteca personal y listas:** organiza tus libros locales o descargados, crea y edita listas personalizadas, importa y exporta colecciones compatibles con **Mistbook** (CSV/JSON) y desbloquea hasta **18 logros en 5 categorías** en tu perfil.
- **Lector integrado EPUB y PDF:** ajusta tamaño de fuente, tipografías de lectura (como Literata, Atkinson Hyperlegible u OpenDyslexic), modo oscuro, filtro de luz azul y sincronización de progreso.
- **Catálogo multi-fuente:** busca ediciones en fuentes abiertas (OpenLibrary, Internet Archive, Project Gutenberg) y servicios configurables desde Ajustes.

---

## Compilación desde el código fuente

Requisitos previos: **JDK 21** y **Android SDK**.

```bash
# Ejecutar pruebas unitarias y generar el APK de depuración
./gradlew testProDebugUnitTest assembleProDebug
```

Si deseas conectar la aplicación a tu propia instancia de Firebase, sustituye `app/src/pro/google-services.json` por el de tu proyecto y aplica las reglas incluidas en `firestore.rules` y `storage.rules`.

---

## Seguridad y privacidad

- Si detectas cualquier fallo de seguridad, consulta [SECURITY.md](SECURITY.md) para reportarlo de forma privada mediante *GitHub Security Advisories*.
- No subas ni compartas archivos locales de firma (`*.jks`, `*.keystore`), cuentas de servicio ni `local.properties`.

---

## Créditos y proyectos utilizados

Hipatia se apoya en proyectos y herramientas de código abierto y plataformas culturales abiertas:

- **[OpenlibExtended](https://github.com/warreth/OpenlibExtended)** — Referencia arquitectónica para el motor de búsqueda multi-proveedor, resolución de espejos y normalización de catálogo.
- **[Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit)** — Motor de renderizado EPUB/PDF, navegación y síntesis de voz (TTS).
- **[Jetpack Compose](https://developer.android.com/compose) y Material 3** — Interfaz de usuario declarativa en Kotlin.
- **[Firebase](https://firebase.google.com/)** — Autenticación, sincronización en tiempo real (Cloud Firestore) y almacenamiento (Cloud Storage).
- **[OkHttp](https://square.github.io/okhttp/) (incluyendo DNS-over-HTTPS)** y **[Jsoup](https://jsoup.org/)** — Transporte de red y análisis HTML.
- **[Coil](https://coil-kt.github.io/coil/)** y **[Android Image Cropper](https://github.com/CanHub/Android-Image-Cropper)** — Carga de portadas y recorte de avatares.
- **Fuentes abiertas y ecosistema:** [OpenLibrary](https://openlibrary.org/), [Internet Archive](https://archive.org/), [Gutendex / Project Gutenberg](https://gutendex.com/), [open-slum.org](https://open-slum.org/) y compatibilidad de intercambio con **Mistbook**.

---

## Licencia

Distribuido bajo la licencia **GNU General Public License v3.0 (GPL-3.0)**. Consulta el archivo [LICENSE](LICENSE) para más detalles.
