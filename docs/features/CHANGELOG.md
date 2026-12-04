# Changelog de features

Cronología reconstruida desde `git log`. Formato: fecha · commit · cambio.

## 2026-11-17 — Base
- `c77be05`, `f61e9b3` · Repositorio inicial y README.
- `54f7a7a` · Tema papiro/caramelo.
- `ace93be` · Modelos de UI, datos simulados y destinos de navegación.
- `5815883` · Scaffold, barra inferior y diálogo de perfil.
- `3f01072` · Pantallas Inicio y muro del club.
- `c900f4f` · Calendario y Biblioteca con contenedores de catálogo.

## 2026-11-18 — Perfil, Firebase y primer lector
- `d05470b` · Perfil y Ajustes con cambio de tema en vivo (PR #1).
- `060b070` · Ignorar ficheros locales del IDE.
- `31a4066` · Proyecto Firebase `hipatia-club` y SDK.
- `98798eb` · Modelos Firestore, roles de club y validadores.
- `a05daaa` · Auth y sincronización en tiempo real sin conflictos.
- `1517051` · Pantalla de autenticación y Google Sign-In.
- `e019231` · Onboarding de club y roles (PR #2).
- `f88494f` · Catálogo híbrido Anna's Archive, sanitizador y modelos Kindle.
- `44cea9a` · Almacenamiento local EPUB/PDF y progreso en Firestore.
- `843850e` · Lector tipo Kindle con marcadores y citas.

## 2026-11-27 — Catálogo robusto, Readium y fichas
- `c26fcd0` · Gradle, dependencias y manifiesto.
- `f50c0d2` · DiamWallSolver, WebView, SLUM y validación SSRF.
- `f8c8675` · Soporte PDF/EPUB, TTS, preferencias cifradas y límites ZIP.
- `8445b7a` · Reglas de Firestore endurecidas.
- `ae9b455` · Catálogo conectado al lector y verificación en segundo plano.
- `7a385d4` · Batería de tests ampliada.
- `358d6be`, `f8c84c1` · Integración de Readium 3.4.0 y apertura EPUB/PDF.
- `a9b0cc4` · Lector renovado: tipografía, restaurar, márgenes y contraste.
- `76b6948`, `19110cc`, `d755be5`, `236c2a6` · Enriquecimiento de fichas, sinopsis limpias y pruebas.

## 2026-11-28 — Buscador v2
- `f262136`, `54fc70c`, `04379e5` · Intención de consulta, erratas, ranking, sugerencias con foco, swipe entre pestañas y documentación. Ver [06](06-buscador-biblioteca-v2.md).
- `bdd3b99`, `a0dbb27` · Pre-corrección de erratas en cliente antes de consultar, timeouts no bloqueantes por proveedor (8 s / 22 s), respaldos en paralelo, enfriamiento DoH (60 s) y fix regex ICU en `SearchRanker`.

## 2026-11-29 — Filtro de luz azul automático en el lector
- Opción compartida (activada por defecto) en Ajustes generales y en `ReaderTypographySheet` para activar un filtro de luz azul al abrir el lector (modo nocturno del sistema si ya tiene permiso concedido, o filtro cálido integrado sin permisos adicionales) y desactivarlo al salir o pasar a segundo plano. Ver [04](04-almacenamiento-y-lector.md).

## 2026-12-01 — Club de Lectura completo y soporte multi-club
- Soporte multi-club (`users/{uid}/club_memberships/{clubId}`), migración silenciosa de `activeClubId`, cambio de club activo, archivo automático cuando `memberCount == 1` (`archiveAndLeaveClub`) y transferencia de `ownerUid`.
- Nueva pantalla `ClubManagementScreen`, reglas puras de dominio (`ClubDomainRules`, `ClubCalendarUtils`, `BookRatingKey`), controlador modular `ClubOperationsController` (`ClubUiActions`) y actualización de `firestore.rules` para roles estrictos (`ADMIN`/`SUPERVISOR`/`MEMBER`), protección de `ownerUid` y estados vacíos reales.
- Valoraciones globales en medias estrellas (`users/{uid}/book_ratings/{ratingKey}`, `0.5..5.0`) con sección «Mis valoraciones» en `ProfileScreen`, puntuaciones individuales visibles en libros del club y desglose de progreso restringido a `ADMIN`/`SUPERVISOR` en `BookDetailSheet`.
- Encuestas con propuestas de miembros (máx. 2 sin duplicados, búsqueda local y remota con reanudación vía `PendingChallengeAction.PollProposalSearch` tras verificación web) y cierre con aplicación automática del ganador como Libro del Mes.
- Muro interactivo en `ClubScreen` (reacciones *toggle*, hilo en subcolección `comments`, edición restringida y moderación) y calendario dinámico basado en `YearMonth` con CRUD de eventos en `CalendarScreen`. Ver [02](02-autenticacion-club-firestore.md).

## 2026-12-02 — Bloque 1 y Bloque 2 (notificaciones, estilo y mejoras multi-club)
- `1e2d49a` · **Bloque 1 (notificaciones locales)**: canales Android (`club_events`, `club_activity`), recordatorios de sesiones con WorkManager (`HipatiaNotificationManager`, `ClubReminderWorker`, `ReminderSchedulePlanner`) y preferencias de notificación sincronizadas en Firestore (`notifyNewPolls`, `notifyClubSessions`, `notifyThoughtReplies`).
- `81cd45d` · **Bloque 1 (estilo y tipografía)**: reglas permanentes de estilo (`.agents/rules/estilo-textos-hipatia.md`) y sincronización por cuenta (`.agents/rules/sincronizacion-tiempo-real-cuenta.md`), mayor interlineado editorial en `Type.kt`, `HipatiaTextSpacing` y copy natural sin tecnicismos.
- `fe6ef26` · **Bloque 1 (avisos in-app)**: sistema `HipatiaToastHost` (`SUCCESS`, `INFO`, `ERROR`) integrado en `HipatiaAppShell` con errores y confirmaciones visibles y recordatorios de actividad en tiempo real.
- **Bloque 2 (código único y borrado definitivo)**: códigos de invitación siempre autogenerados y únicos (`InviteCodeGenerator`) en fundación y regeneración (caducando el código anterior), eliminación definitiva del club y limpieza paginada de subcolecciones cuando queda 1 único miembro (`LeaveClubPolicy.DELETE_LAST_MEMBER`, `deleteClubAsLastMember`, actualización de `firestore.rules` y diálogo de doble confirmación).
- **Bloque 2 (selector rápido multi-club)**: `ClubSwitcherSheet` accesible desde `HipatiaTopBar` para cambiar de club activo en un toque, ir a gestionar/detalles del club o añadir un club, además de tarjetas mejoradas en «Mis clubes» (`ProfileScreen` y `ClubManagementScreen`). Ver [02](02-autenticacion-club-firestore.md).
- **Bloque 3 (valoraciones con reseña y sistema de listas)**:
  - **Reseñas con nota de texto y confirmación**: borrador local en `BookDetailSheet` con nota opcional (`reviewNote`, máx. 1000 caracteres), diálogo de confirmación antes de guardar o eliminar (`deleteBookRating`), visualización en `ClubBookRatingsCard` (`reviewNotesByUser`) y en «Mis valoraciones» de `ProfileScreen`.
  - **Sistema de listas de lectura**: lista por defecto «Futuras lecturas» (`list_future_reads`, no eliminable) y listas personalizadas con privacidad `Privada`, `Solo mi club` o `Pública` sincronizadas en tiempo real con Firestore y reglas dedicadas en `firestore.rules`; selector rápido `BookListPickerSheet`, pestaña «Listas» y accesos directos en `LibraryScreen`, y gestión completa en «Mis listas» de `ProfileScreen`. Ver [02](02-autenticacion-club-firestore.md).

## 2026-12-03 — Bloque 4 (personalización de perfil y seguridad de cuenta)
- **Foto de perfil recortable y avatar reutilizable**: integración de Photo Picker (`PickVisualMedia`), CanHub `android-image-cropper` (`CropImageContract` 1:1 con `CropImageActivity`), `Coil` (`UserAvatar` con fallback a iniciales) y subida a Firebase Storage (`avatars/{uid}/profile.jpg`, `storage.rules`) reflejada en `HipatiaTopBar`, `ProfileAccountDialog`, `ProfileScreen` y `PublicProfileSheet`.
- **Perfil enriquecido, escaparate y logros**: edición de nombre, `bio` (hasta 300 caracteres) y cambio atómico de `@alias` (`updateUserProfileAndHandle`), sección **Escaparate** (hasta 4 libros destacados con apertura directa de ficha) y motor puro de insignias (`ProfileBadgesEngine`) con 7 logros automáticos.
- **Perfil público sin PII (`public_profiles/{uid}`)**: nueva colección y hoja modal `PublicProfileSheet` accesible al pulsar cualquier miembro en `ProfileScreen` y `ClubManagementScreen`, mostrando avatar, `@alias`, bio, escaparate, logros y listas compartidas sin exponer correo ni código de invitación.
- **Seguridad y ciclo completo de cuenta**: diálogo «¿Has olvidado tu contraseña?» en `AuthScreen`, tarjeta **«Seguridad y cuenta»** en `SettingsScreen` con cambio de contraseña previa reautenticación y borrado integral de cuenta (reautenticación por contraseña o nuevo `idToken` de Google, bloqueo ante clubes con `memberCount > 1` donde sea propietario o único `ADMIN`, limpieza de clubes/subcolecciones/Storage/Firestore y eliminación de `FirebaseUser`). Ver [02](02-autenticacion-club-firestore.md).

## 2026-12-03 — Bloque 5 (revisión de estilo visual)
- **Tokens de forma, color y tipografía (`ui/theme/`)**: nueva escala `HipatiaShapes` en `Shape.kt` (`6/10/16/22 dp` + `extraLarge` superior `22.dp`), tipografía editorial `Literata` en titulares vía `HipatiaDisplayFontFamily` combinada con `SansSerif` en cuerpo/etiquetas (`Type.kt`), y ajuste de contraste en modo oscuro con `WaxSealErrorDark` (`Color.kt`, `Theme.kt`).
- **Componentes de superficie (`HipatiaSurfaceComponents.kt`)**: introducción de `HipatiaCard` (superficie plana `0.dp` con `BorderStroke` de `1.dp` / `1.5.dp`) y `HipatiaModalSheet` (`ModalBottomSheet` con `extraLarge` y tirador sutil), reservando la elevación para FAB, toast, diálogos y hojas modales.
- **Iconografía unificada y vectores propios**: adopción de `Icons.Outlined.*` en reposo y `Icons.Filled.*` solo en estado activo/seleccionado (eliminando `Icons.Default.*`), junto con 8 `VectorDrawable` propios en `res/drawable/` (`ic_hipatia_emblem.xml` y 7 `ic_badge_*.xml`). Ver [01](01-fundacion-tema-navegacion.md) y `.agents/rules/estilo-textos-hipatia.md`.
