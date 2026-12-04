# 01 · Fundación: tema, navegación y pantallas base

- **Estado:** estable
- **Commits:** `54f7a7a`, `ace93be`, `5815883`, `3f01072`, `c900f4f`, `d05470b` (17–18 nov 2026), rama `base_inicial_front` (PR #1)

## Objetivo
Dejar la base visual y de navegación de la app de club de lectura antes de conectar datos reales.

## Funcionamiento
- **Identidad visual** «papiro y caramelo» con selector de tema en vivo (claro/oscuro/sistema) desde Ajustes.
- **Shell principal**: `Scaffold` con barra inferior, destinos de navegación y diálogo de perfil al estilo Google.
- **Pantallas**: Inicio, Muro de pensamientos del club, Calendario, Biblioteca (pestañas Leídos / Descargados / Catálogo), Perfil y Ajustes.
- Modelos de UI y datos simulados (`HipatiaMockData`) para desarrollar sin backend.

## Archivos clave
`ui/theme/` (`Color.kt`, `Theme.kt`, `Shape.kt`, `Type.kt`), `ui/components/HipatiaSurfaceComponents.kt`, `ui/model/HipatiaModels.kt`, `ui/HipatiaAppShell.kt`, `ui/screens/*`, `ui/mock/HipatiaMockData.kt`, `res/drawable/ic_*.xml`.

## Tema, formas, tipografía, iconografía y componentes de superficie
- **Paleta y errores en tema oscuro (`Color.kt`, `Theme.kt`)**: identidad cálida «papiro y caramelo» en claro y «cuero oscuro» en oscuro, con el token `WaxSealErrorDark` (`0xFFF2B8B5` sobre `OnWaxSealErrorDark` `0xFF601410`) para garantizar contraste suficiente en mensajes y estados de error en modo oscuro.
- **Escala de formas (`Shape.kt`)**: `HipatiaShapes` define radios de `6.dp` (`extraSmall`), `10.dp` (`small`), `16.dp` (`medium`), `22.dp` (`large`) y `22.dp` en esquinas superiores (`extraLarge`), complementados por `CircleShape` en avatares y chips circulares.
- **Tipografía editorial (`Type.kt`)**: `Literata` (`R.font.literata_regular` mediante `HipatiaDisplayFontFamily`) en `headlineLarge`, `headlineMedium`, `headlineSmall`, `titleLarge` y `titleMedium`; `FontFamily.SansSerif` para `titleSmall`, cuerpo (`body*`) y etiquetas (`label*`), junto con los espaciados `HipatiaTextSpacing`.
- **Componentes de superficie (`HipatiaSurfaceComponents.kt`)**:
  - `HipatiaCard` (variante estándar e interactiva con `onClick`): superficie plana (`defaultElevation = 0.dp`) delimitada por `BorderStroke` (`1.dp` en `outlineVariant` o `1.5.dp` en `primary` cuando `selected = true`). La elevación queda reservada a FAB, avisos toast, diálogos y hojas modales.
  - `HipatiaModalSheet`: envoltorio sobre `ModalBottomSheet` con forma `MaterialTheme.shapes.extraLarge`, fondo `surface` y tirador `outlineVariant`.
- **Iconografía**: política estricta de `Icons.Outlined.*` en reposo y `Icons.Filled.*` solo para estados activos o seleccionados (sin `Icons.Default.*`), acompañada de 8 vectores propios en `res/drawable/` (`ic_hipatia_emblem.xml` y los 7 `ic_badge_*.xml` mapeados en `hipatiaBadgeDrawableRes`).

## Decisiones y límites
- Compose + Material 3; el tema se persiste en preferencias.
- Los datos simulados siguen sirviendo como catálogo base cuando no hay red.
