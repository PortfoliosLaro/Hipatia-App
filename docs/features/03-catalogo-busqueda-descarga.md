# 03 · Catálogo, búsqueda y descarga

- **Estado:** estable (la mejora del buscador está en [06](06-buscador-biblioteca-v2.md))
- **Commits:** `f88494f` (18 nov), `f50c0d2`, `ae9b455`, `7a385d4` (27 nov); plan base en `docs/superpowers/plans/2026-11-24-reforma-busqueda-descarga-annas-archive.md`

## Objetivo
Buscar y descargar EPUB/PDF de forma autónoma desde varias fuentes, sin servidor propio.

## Funcionamiento
- **Proveedores** (`SearchManager.kt`): Z-Library (eAPI autenticada o espejos web), LibGen, Anna's Archive y WeLib; en modo Automático se lanzan Z-Library y LibGen en paralelo y, si no hay resultados, se baja en cascada a WeLib y Anna's, y después a fuentes abiertas (Internet Archive y Gutendex).
- **Espejos** gestionados por `SlumCatalogueManager` con registro de fallos/éxitos.
- **Retos anti-bot**: `DiamWallSolver` y `BackgroundChallengeSolver`; cuando hace falta intervención se lanza `WebVerificationRequiredException` y se muestra la verificación al usuario.
- **Seguridad**: validación SSRF de URLs, límites de tamaño y de descompresión ZIP.
- **Sugerencias** de búsqueda con `GoogleSuggestApi`; tendencias y categorías vía OpenLibrary.
- **Tests**: batería ampliada para DiamWall, parsers, almacenamiento y seguridad.

## Archivos clave
`data/catalog/*`, `data/network/*`, `domain/library/LibrarySanitizer.kt`.

## Decisiones y límites
- Nunca se oculta un reto anti-bot en un WebView invisible.
- Los espejos cambian a menudo; se tratan como configuración, no como constantes.
