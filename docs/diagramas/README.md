# Diagramas

**Solo se versionan las fuentes.** Los `.mmd` se leen bien en texto plano; los PNG se borraron por ser artefactos regenerables (2,6 MB de binario que no se puede diffear). Desde F3 hay una segunda clase de fuente, los `.architecture.json` de **Archify**, que rinden a un HTML interactivo — misma regla: se versiona el JSON, nunca el HTML de ~800 KB ni las capturas que deja su verificación. Los dos comandos de regeneración están al final.

Los diagramas del **modelo heredado** (`00`–`04`) ya cumplieron su función y se eliminaron. Lo que salió de revisarlos está en las ADRs de `../adr/`.

## Modelo objetivo (ER)

Reflejan el schema de la skill `arquitectura` §4, resultado de las decisiones del modelo de datos (sobre todo `ADR-03`). Sin columnas de auditoría repetitivas: el DDL completo está en la skill (§4.4).

| Diagrama | Qué cubre |
|---|---|
| [`11-objetivo-identidad.mmd`](11-objetivo-identidad.mmd) | `users`, `roles`, `users_roles`, `user_role_changes`, `user_status_changes`, `refresh_tokens`, `approval_requests`, `notifications`, `impersonation_sessions`, `system_settings`, `system_setting_changes`, `audit_logs`. Los cuatro roles y el mecanismo único de aprobaciones. |
| [`12-objetivo-mesa.mmd`](12-objetivo-mesa.mmd) | `game_tables`, `table_types`, `masters`, `table_schedules`, `table_sessions`, `session_attendance`, `table_status_changes`. |
| [`13-objetivo-ingreso.mmd`](13-objetivo-ingreso.mmd) | `table_registrations` sin `UNIQUE`, `registration_rejections`, `registration_status_changes`, `registration_files`. |
| [`14-objetivo-peticiones-archivos.mmd`](14-objetivo-peticiones-archivos.mmd) | `table_tasks`, `task_submissions`, `submission_files`, `task_files`, `files` rediseñada, `file_categories` y `table_files`. |
| [`15-objetivo-catalogos.mmd`](15-objetivo-catalogos.mmd) | `systems`, `tags`, `platforms` con `canonical_id`, sus tres puentes, y `table_types` sin sinónimos. |
| [`16-objetivo-comentarios.mmd`](16-objetivo-comentarios.mmd) | `comment_drafts` (con autor) → `comments` (anónima), más `comment_quotas`, `system_feedback` y `feedback_quotas`. **Se ve dónde se corta el anonimato.** |

## Flujos

| Diagrama | Qué cubre |
|---|---|
| [`17-notificaciones.mmd`](17-notificaciones.mmd) | Motor de notificaciones: la personal como fila en `notifications`, la bandeja de admins como **vista** sobre el trabajo pendiente, el ciclo de reserva y el mensaje como señal de invalidación. |
| [`19-choque-horarios.mmd`](19-choque-horarios.mmd) | Las cuatro reglas de ADR-08 §2: qué cuenta como choque —intervalo semiabierto en UTC, con envoltura semanal— y qué pasa en cada uno de los tres momentos (el master se compromete, el jugador se postula, el master acepta). **Dónde se bloquea y dónde solo se avisa.** |

## Interactivos (Archify)

Fuente `.architecture.json`, salida HTML autocontenida con temas claro/oscuro, zoom, búsqueda y exportación. La salida está en `.gitignore`.

Los cuatro de navegación (ADR-01 §10) tienen **un nodo por ruta del router** y marcan en el sublabel la clasificación de F4.1 —sin puerta, entrada única, callejón, cruce de contexto—, que además se puede recorrer como capítulos desde el visor. Fijan el commit del que se leyó la evidencia, así que un diagrama viejo se delata solo.

| Diagrama | Qué cubre |
|---|---|
| [`21-navegacion-general.architecture.json`](21-navegacion-general.architecture.json) | **Del login a los tres contextos.** Guardia de sesión, `/login`, Discord, `/auth/callback` y sus salidas, `/onboarding`, `/` (`RootRedirect`), el `AppHeader` como riel común, las cuatro transversales, los tres hogares, el 404 y las guardias de contexto (ADR-20 §2). |
| [`22-navegacion-jugador.architecture.json`](22-navegacion-jugador.architecture.json) | Las 8 rutas de `/player`, una por nodo, con cada entrada de fuera del contexto —tipo de notificación, `/my/schedule`, pestañas del master, `UserMenu`— como ficha pegada a su destino. |
| [`23-navegacion-master.architecture.json`](23-navegacion-master.architecture.json) | `/master`, el listado, crear, editar y las **siete pestañas** de `/master/tables/:id`, con los cinco destinos de la bandeja (`MasterWorkItemList`) y los de las notificaciones. |
| [`24-navegacion-admin.architecture.json`](24-navegacion-admin.architecture.json) | La home `/admin` (ADR-20 §3), las siete secciones y su única puerta, `AdminSectionNav`, detrás de la guardia Admin u Owner (ADR-20 §2). Se ve de un vistazo que casi ninguna sale a ningún lado: la excepción es `/admin/catalogs`, que abre el lienzo de un grupo (ADR-12 §7) y vuelve. |

## Ciclos de vida

| Diagrama | Qué cubre |
|---|---|
| [`05-ciclo-mesa.mmd`](05-ciclo-mesa.mmd) | Máquina de estados de la mesa, con `ChangesRequested`, `PauseRequested`, `FinishRequested` y `CancelRequested`. |
| [`06-ciclo-solicitud.mmd`](06-ciclo-solicitud.mmd) | Ciclo de una postulación: N por mesa, una activa, veto acotado. |
| [`07-ciclo-comentario.mmd`](07-ciclo-comentario.mmd) | Borrador → confirmado al cerrar la mesa → moderación → karma. |

## Regenerar

```bash
cd docs/diagramas
PUPPETEER_EXECUTABLE_PATH="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
  npx -y @mermaid-js/mermaid-cli -i 12-objetivo-mesa.mmd -o 12-objetivo-mesa.mmd -b white -s 3
```

`PUPPETEER_EXECUTABLE_PATH` evita que mermaid-cli descargue su propio Chromium.

Para los interactivos, con la skill `archify` instalada en `~/.claude/skills/`:

```bash
ARCHIFY=~/.claude/skills/archify
for d in 21-navegacion-general 22-navegacion-jugador 23-navegacion-master 24-navegacion-admin; do
  node $ARCHIFY/bin/archify.mjs deliver architecture \
    docs/diagramas/$d.architecture.json docs/diagramas/$d.html \
    --quality showcase --repo-root .
  node $ARCHIFY/bin/archify.mjs visual-check docs/diagramas/$d.html --json
done
```

`--repo-root` es lo que hace que las citas `sources` de cada nodo se verifiquen contra los
archivos reales: si una ruta deja de existir, la entrega falla en vez de publicar un diagrama que
miente. `meta.repository.revision` deja fijado el commit del que se leyó esa evidencia.
