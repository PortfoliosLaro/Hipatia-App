# Hipatia

Aplicación Android (Kotlin + Jetpack Compose + Material 3) para clubes de lectura, biblioteca personal y lector integrado de EPUB/PDF.

## Versión actual

- **0.1.0-beta**

## Funcionalidades principales

- **Club de lectura en tiempo real:** lectura actual, progreso compartido, valoraciones, reseñas, encuestas de próxima lectura (hasta 2 votos por usuario, máximo 1 en propuestas propias), citas/destacados y calendario sincronizado con recordatorios.
- **Biblioteca personal y listas:** gestión de libros locales y descargados, creación/edición de listas personalizadas, importación y exportación compatible con Mistbook (CSV/JSON) y perfil con 18 logros en 5 categorías.
- **Lector integrado:** lectura de EPUB y PDF con modo oscuro, tamaño de fuente, filtro de luz azul y guardado automático de progreso.
- **Catálogo y fuentes:** búsqueda multi-proveedor con resolución DoH, fuentes abiertas (OpenLibrary, Internet Archive, Gutendex) y gestión de espejos desde Ajustes con control granular de confianza.

## Entornos y compilación

El proyecto separa los entornos **DES** y **PRO** mediante `productFlavors` (`des` y `pro`):

```bash
# Compilar y ejecutar pruebas unitarias (DES y PRO)
.\gradlew.bat testDesDebugUnitTest testProDebugUnitTest assembleDesDebug assembleProDebug
```

Para compilar con tu propio proyecto de Firebase, coloca tu `google-services.json` en `app/src/des/` y `app/src/pro/` y despliega las reglas incluidas:

```bash
firebase deploy --only firestore:rules,storage -P des
```

## Seguridad y privacidad

- Reglas estrictas en [firestore.rules](firestore.rules) y [storage.rules](storage.rules) con validación de membresía, esquema y propiedad de documentos.
- Las credenciales locales, almacenes de claves (`*.jks`, `*.keystore`), cuentas de servicio y tokens están excluidos en [.gitignore](.gitignore).
- Los espejos web pueden activarse, desactivarse o reordenarse individualmente desde Ajustes; desactivar un dominio revoca inmediatamente el envío de credenciales y la captura de cookies de sesión para ese host.

## Licencia

Este proyecto se distribuye bajo la licencia **GNU General Public License v3.0 (GPL-3.0)**. Consulta el archivo [LICENSE](LICENSE) para más detalles.
