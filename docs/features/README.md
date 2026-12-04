# Documentación de features de Hipatia

Registro vivo de las funcionalidades de la app, reconstruido desde el historial de Git (17-nov-2026 → hoy). Cada ficha explica **qué se hizo, por qué y dónde está**, para no perder el hilo del proyecto.

## Índice

| Ficha | Área | Estado |
|---|---|---|
| [01-fundacion-tema-navegacion.md](01-fundacion-tema-navegacion.md) | Tema, shell, pantallas base | Estable |
| [02-autenticacion-club-firestore.md](02-autenticacion-club-firestore.md) | Auth, clubes, sincronización, reglas | Estable |
| [03-catalogo-busqueda-descarga.md](03-catalogo-busqueda-descarga.md) | Proveedores, descarga, seguridad de red | Estable |
| [04-almacenamiento-y-lector.md](04-almacenamiento-y-lector.md) | EPUB/PDF, Readium, TTS, ajustes de lectura | Estable |
| [05-fichas-de-libro-y-sinopsis.md](05-fichas-de-libro-y-sinopsis.md) | Enriquecimiento de fichas y sinopsis limpias | Estable |
| [06-buscador-biblioteca-v2.md](06-buscador-biblioteca-v2.md) | Intención, erratas, ranking, swipe de pestañas | En desarrollo |
| [CHANGELOG.md](CHANGELOG.md) | Cronología por commit | Vivo |

## Plantilla para una ficha nueva

```markdown
# NN · Nombre de la feature
- **Estado:** en desarrollo | estable | obsoleta
- **Rama / commits:** `feature/...` · `abc1234`
## Objetivo
## Funcionamiento
## Archivos clave
## Decisiones y límites conocidos
## Pruebas
```

## Convenciones

- Documentación en español, nombres de archivo en `kebab-case`.
- Actualizar la ficha y el [CHANGELOG.md](CHANGELOG.md) en la misma rama que cambia la feature.
- Los planes de implementación viven en `docs/superpowers/plans/`.
