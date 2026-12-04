# 05 · Fichas de libro y sinopsis limpias

- **Estado:** estable
- **Commits:** `d755be5`, `76b6948`, `19110cc`, `236c2a6` (27 nov, rama `feature/servicio_biblioteca`)

## Objetivo
Que la ficha de cada libro muestre siempre una sinopsis legible, aunque la fuente no la traiga o la traiga corrupta.

## Funcionamiento
- **Enriquecimiento bajo demanda** al abrir la ficha (`enrichBookMetadata`): Z-Library eAPI (`/eapi/book/{id}/{hash}`), Apple Books, Google Books y OpenLibrary en paralelo; segunda pasada solo por título si ninguna da una sinopsis válida.
- **Rotación** entre fuentes cuando una sinopsis está corrupta (mojibake, `U+FFFD`, exceso de símbolos).
- **Limpieza** (`LibrarySanitizer.stripHtmlAndNormalize`): decodifica entidades HTML numéricas, hexadecimales y con nombre (`&#xa0;`, `&#x2014;`…) y detecta sinopsis sintéticas («Edición disponible en…»).
- La ficha y las tarjetas de la biblioteca normalizan el texto al renderizar.

## Archivos clave
`ShadowCatalogRepository.kt`, `ZLibraryEapiClient.kt`, `LibrarySanitizer.kt`, `BookDetailSheet.kt`, `HipatiaSessionViewModel.enrichBookDetail`.

## Pruebas
`BookDetailEnrichmentTest` (parsers, fusión editorial, rotación, entidades).
