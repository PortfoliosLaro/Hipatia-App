# 06 · Buscador de biblioteca v2

- **Estado:** en desarrollo (rama propuesta `feature/buscador_biblioteca_v2`)
- **Plan:** aprobado el 28-nov-2026

## Objetivo
Un buscador más certero y permisivo, inspirado en OpenLibExtended, sin perder relevancia: entender «Piranesi español / spanish / es», tolerar erratas («Piranedi»), desambiguar por autor y no mostrar sugerencias sin foco; además, navegar entre pestañas deslizando.

## Funcionamiento
1. **Intención** (`QueryIntentParser`): separa título, idioma, formato (`epub`/`pdf`) y autor explícito (`autor:`, `by`, ` - `). El idioma es una **preferencia blanda**: sube las ediciones en ese idioma pero no oculta las demás. Los códigos de dos letras solo cuentan al final y nunca se deja el título vacío. Los idiomas se registran en `SearchLanguages` (añadir uno nuevo = una entrada).
2. **Proveedores y resiliencia de red**: Z-Library consulta en paralelo el idioma pedido y el global y fusiona (idioma primero). Cada proveedor tiene un límite no bloqueante de **8 s** y, si Z-Library + LibGen no encuentran resultados, WeLib, Anna's Archive y las fuentes abiertas (Internet Archive / Gutendex) corren **en paralelo** dentro de un límite global de **22 s**. `GoogleSuggestApi` desactiva DoH (`enableDoh = false`) y `FallbackDohDns` aplica un enfriamiento de **60 s** si los servidores DoH fallan.
3. **Erratas** (`QuerySpellCorrector` + `FuzzyMatcher`): antes de llamar a los proveedores en página 1, el cliente intenta corregir con el vocabulario local y, si no basta, consulta `GoogleSuggestApi` (límite 2,5 s) para enviar el término limpio desde el primer intento. Usa `java-string-similarity` (Damerau-Levenshtein y Jaro-Winkler) con umbrales según la longitud de la palabra. La UI informa de «Mostrando resultados para «X» en lugar de «Y»».
4. **Ranking** (`SearchRanker`), pensado para cómo salen los títulos en Z-Library: ignora etiquetas `(Spanish Edition)` y series, separa subtítulos, compara autores «Apellido, Nombre; Otro», premia título exacto, cobertura difusa, autor, idioma y EPUB, y penaliza resúmenes/guías de estudio y colecciones. El orden original del proveedor se conserva como desempate.
5. **Sugerencias**: solo visibles con el campo enfocado; desaparecen al tocar fuera, al hacer scroll o al enviar.
6. **Swipe entre pestañas** (`SwipeableTabScaffold`, `HorizontalPager`): reutilizable para futuras pantallas paginadas.

## Archivos clave
`data/catalog/search/*`, `ShadowCatalogRepository.searchCatalog`, `SearchManager.kt` (`languageHint`), `ui/components/SwipeableTabScaffold.kt`, `LibraryScreen.kt`, `HipatiaModels.filterCatalogBooks`.

## Límites conocidos
- «es» o «en» al final de un título real («Qué es») se interpretan como idioma; el reintento con el texto original lo mitiga.
- Anna's Archive, LibGen y WeLib no reciben el idioma como parámetro: el ranking lo aplica a posteriori.

## Pruebas
`SearchIntentAndRankingTest`.
