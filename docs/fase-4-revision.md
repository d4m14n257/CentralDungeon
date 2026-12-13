# F4 — Revisión: implementación

> **Cómo se revisa lo construido.** F4 no entrega producto: entrega **saber qué hay, quién lo alcanza y qué está roto**, con nombre y apellido.
>
> Nace de ADR-01 §3. `plan-desarrollo.md` §4 dice qué cubre; acá está el detalle de las seis rebanadas y el instrumento de cada una.
>
> **Documento vivo mientras F4 esté abierta.** Cada rebanada se marca terminada acá con sus hallazgos y su triaje.
>
> **No confundir con F3.5**, que es la quinta rebanada de F3 —la configuración editable de ADR-17 §3 y ADR-07 §5— y está cerrada. La fase de revisión entre F3 y F5 es esta, F4.

## 1. Por qué existe esta fase

F1.7 intentó la revisión por fase y funcionó: encontró dos huecos de navegación reales y los corrigió. Pero encontró **lo que podía encontrar**, porque revisó F1 contra F1.

Lo que de verdad se rompe está en las costuras entre actores, y **una costura no se puede mirar hasta que existen sus dos lados**:

- **La matriz de roles** no tiene respuesta hasta que los cuatro roles están construidos. Revisarla en F1 es revisar un tercio y darla por buena.
- **Una prueba de IDOR necesita dos actores con derechos distintos.** Con un solo rol construido no hay contra quién probar.
- **El veto de F3.4 excluye al vetado de seis vías de lectura**, y una de ellas —los archivos— la anotó ADR-14 §2 durante F1.4, meses antes de que el veto existiera.
- **El mapa de la interfaz completo** no existe hasta que existen todas las pantallas. Un huérfano en F1 podía ser «alcance de F2 anotado a propósito»; en F4 ya no hay fase siguiente que lo justifique.

Y hay un recurso escaso que es **la atención del cliente**. Gastarla tres veces sobre tres productos parciales, y otra vez sobre el entero, desperdicia justamente las pasadas que importan. F4 la concentra en una.

**Lo que F4 no es.** No es «escribir los tests que las fases no escribieron». Toda regla de negocio llegó con su test unitario escrito por quien la escribió — eso no se movió y no se negocia (`plan-desarrollo.md` §6). F4 escribe el nivel que ningún constructor podía cubrir solo: el que cruza fases, roles y actores.

## 2. Con qué empieza

**No empieza en cero.** Cada fase cerró entregando su **deuda de revisión** —el punto 5 nuevo de `plan-desarrollo.md` §6—, así que F4 arranca con una lista escrita en vez de redescubriendo. Los documentos de implementación de F1, F2 y F3 se borraron en F4.0 (git conserva la historia); **sus tres listas viven ahora acá**, juntas y ordenadas por la rebanada que las verifica.

### 2.1 La deuda heredada de F1, F2 y F3

| Deuda | De dónde viene | La verifica |
|---|---|---|
| Los cuatro estados de cada pantalla de F1, F2 y F3, el viewport de 375 px y el contraste de lo nuevo, verificados y no asumidos | punto 5 viejo de §6, que ADR-01 §3 movió acá; repetido en cada rebanada de F3 | F4.1 — **verificado**: M6–M13 |
| Que cada pantalla sea alcanzable **navegando**. F2 solo lo comprobó para `/player/history` | F1.7, F2 | F4.1 — **triado**: el ledger, M22–M27 y M30 |
| ~~El `<Dialog>` del historial de roles en móvil, que según ADR-21 §7 debería ser sheet desde abajo~~ — **resuelto en §2.4**: ADR-21 §7 retiró el *sheet* | F3.1 | F4.1 |
| El badge `Vetado` y el aviso de retroactividad **renderizados** en los dos temas: los tokens están medidos, la pantalla no | F3.4, F3.5 | F4.1 — **verificado**: se ven bien en los dos temas |
| El inglés renderizado: la paridad de claves está verificada, pero los tests corren en `es` | F3.3, F3.5 | F4.1 — **verificado**: sin claves crudas; lo que queda, en M15 |
| `/admin/requests` pone su default `Pending` en la caja y no en la URL: se aparta de ADR-12 §7, y un criterio tipeado se **suma** al chip | F3.2 | F4.1 — **triado**: M28, **decidido** el 2026-11-01 (ADR-22 «Buscadores» §6) |
| `PlayerBan` visible en `/admin/requests` pero no resoluble ahí: que la pantalla **no ofrezca** los botones a un admin no se miró | F3.4 | F4.1 — **triado**: M5, sí los ofrece |
| **Crear y editar una mesa son dos pantallas que repiten lo mismo a mano**: el asistente `MasterTableCreatePage` y el formulario `MasterTableEditPage` comparten el esquema de validación, pero cada uno escribe los mismos ocho campos y la lógica de la agenda (`MasterTableCreatePage.tsx:142-152` es `MasterTableEditPage.tsx:123-130`). No se fusionan —uno va por pasos y el otro en una página—: se proponen bloques compartidos de campos y agenda que usen los dos. El usuario pidió no tocarlo todavía | F1.2 «Agenda, horarios y wizard completo» | F4.5 «La revisión mano a mano» |
| **Las features del backend se agrupan bajo `feature/`**: hoy los catorce paquetes de dominio (`adminqueue`, `approvals`, `auth`, `catalogs`, `dashboard`, `files`, `health`, `notifications`, `profiles`, `registrations`, `settings`, `tables`, `tasks`, `users`) cuelgan sueltos de `com.centraldungeon`, al lado de `common/`. El usuario pide `com.centraldungeon.features.<nombre>/`, para que la raíz tenga solo `CentralDungeonApplication`, `common/` y `features/`. **Es una decisión nueva**: corrige ADR-04 «Backend y contrato de la API» §1 «El código se organiza por feature, con las capas adentro» y su regla en la skill `arquitectura` §2.1 (`references/backend/paquetes.md`, y el resumen del `SKILL.md`), más la línea de «Stack» de `CLAUDE.md`. Se hace en un commit propio que solo mueve paquetes, sin cambiar comportamiento, con `./mvnw verify` en verde antes y después, y moviendo también los tests (`backend/src/test/...`) y los `{@link}` del Javadoc. **Decidido por el usuario el 2026-10-24**: (1) `features`, en plural, igual que el `src/features/` del frontend; (2) `health` no es dominio y va a `common/`; (3) `adminqueue` se renombra **en los dos lados**: paquete, clases `AdminQueue*`, endpoint `/api/v1/admin-queue`, la feature `frontend/src/features/adminQueue`, la ruta `/admin/queue` y las claves de `paths.ts`, `limits.ts` y `query.ts`, unos 54 archivos. La pantalla y ADR-16 «Pedidos con aprobación y bandeja» ya la llaman «Bandeja». **El nombre nuevo es `queue`**: la bandeja ya vive dentro de admin, así que el prefijo sobra. Queda `features/queue`, con `QueueService`, `QueueController`, `QueueClaimRule`, `QueueSource` y el resto de las clases; el endpoint pasa a `/api/v1/admin/queue`, al lado de `/admin/users` y `/admin/files` (hoy `/api/v1/admin-queue` es el único que no cuelga de `/api/v1/admin/`), y en el frontend queda `src/features/queue`. La ruta `/admin/queue` no cambia. Planea Opus 5.5 y ejecuta Sonnet 5.5 (§2.6) | Pedido del usuario, 2026-10-24 | F4.5 «La revisión mano a mano» — **Hecho** el 2026-11-22: la decisión, en ADR-04 «Backend y contrato de la API» §1 «El código se organiza por feature, con las capas adentro» |
| **El código deja de citar la documentación agéntica**: unas 5.400 citas —3.118 en Java y 2.248 en TypeScript, en unos 830 archivos, a 2026-10-24— a ADRs, secciones de skill, reglas duras, fases y hallazgos, en Javadoc, JSDoc, comentarios de línea, `@DisplayName` y logs. La regla ya cambió (ADR-01 «Proyecto, proceso y conocimiento» §12 «La documentación del código se explica sola») y el código nuevo no agrega ninguna; esta fila es el barrido de lo que existe. Si el comentario ya explica el porqué, la cita se borra; si la cita era el único porqué, se escribe en inglés con palabras propias. Las migraciones aplicadas no se tocan (regla dura 9 «Todo cambio de schema es una migración nueva»). **Va al final de F4**, después de mover los paquetes a `features/`: los dos cambios tocan casi todos los archivos, y en ese orden el barrido trabaja sobre las rutas definitivas y no choca con los cambios de F4.5. Planea Opus 5.5 (el criterio de borrar o reescribir, y el reparto); ejecuta Sonnet 5.5, un agente por feature en paralelo, y Opus 5.5 revisa por muestreo. Se verifica con `grep -rE "ADR-[0-9]|arquitectura §|diseno §|regla dura|hard rule" backend/src frontend/src frontend/e2e` vacío, salvo `db/migration/`, y con `./mvnw verify`, `npm run test` y `npx tsc -b` en verde | Pedido del usuario, 2026-10-24 | F4.5 «La revisión mano a mano» |
| `tables.max_players_cap` no se enuncia al escribir el cupo: el formulario no lo pide a `useClientLimits` (principio 2, ADR-17 §4) | F3.5 | F4.1 — **triado**: M14 |
| ~~`pageSize.adminQueue` sirve a dos pantallas y el nombre quedó significando la otra~~ — **resuelto en §2.3**: ahora es `pageSize.admin` y sirve a las seis (ADR-21 §11) | F3.3 | F4.1 — cosmético |
| `GET /api/v1/files/{fileId}` —solo se consume `/content`— y los hooks montados en cero lugares (`useCatalogValue`, `useUploadFile`) | F1.7, confirmado por el barrido de F4 | F4.1 — **triado**: M31 |
| La matriz de visibilidad de perfiles probada con `Player`, `Master` y `Admin`: falta `Owner` y falta el vetado | F2 | F4.2 — **cerrado**: `Owner` probado como `Admin`, y el vetado decidido (ADR-10 «Perfiles» §1) |
| Las tres cosas que se llaman «owner» | F3 §7 | F4.2 — **cerrado**: los tres siguen con nombres distintos en el código. Apareció un cuarto, el dueño de un archivo (`owner` en `AdminFileResponse` y `FileService`), que no se confunde con el rol en su contexto: sin cambio |
| La evicción de las cachés `userAuth` y `systemSettings` observada **como caché**: se probó su efecto por HTTP, no la caché | F3.1, F3.5 | F4.2 — **cerrado**: `AuthCacheIT` |
| Idempotencia de dos revocaciones simultáneas sobre la misma persona: responde `200` y `409`, aceptado a propósito (ADR-06 §2) | F3.1 | F4.2 — **confirmado** el 2026-11-04: se mantiene. **Cerrado en F4.3**: `UserRoleServiceIT` lo fija con dos owners (`200` + `409`, una fila) y encontró el bug con tres (dos filas) |
| `registration_files` frente al borrado lógico: ADR-09 §2 decidió que la fila sobreviva, y no se barrió qué otras lecturas podrían devolverla | F2 | F4.3 — **cerrado**: ninguna lectura la lleva a una respuesta |
| `TestDataService` se rompió por quinta vez. Corregido, pero la clase de error sigue viva | F1.2–F2.2 | F4.3 — **cerrado**: la barrera es `TestDataCleanupIT` (ADR-24 «Testing» §3), y encontró un sexto orden roto |
| Concurrencia del veto contra MySQL real: hay unitario del `409`, no hay IT de dos masters vetando a la vez | F3.4 | F4.3 — **cerrado**: era un bug (dos vetos, dos filas), `RegistrationConcurrencyIT` |
| Dos admins editando el mismo ajuste: `last write wins` a propósito, sin IT que lo recorra | F3.5 | F4.3 — **cerrado**: el historial se salteaba un paso; ahora se serializa (ADR-17 «Configuración y auditoría» §3) |
| El cron real del barrido de huérfanas, el `@Scheduled` de la bandeja en una JVM de producción y el guard de multipart en un arranque real: se prueban los métodos, no el despliegue | F3.2, F3.3, F3.5 | F4.3 — **cerrado**: `ProductionWiringIT` arranca el perfil `prod` |
| La resolución de grupos de catálogo no está acotada | F2.1 | F4.3 — **cerrado**: `@Size(max = 64)` en las listas de ids al escribir una mesa; el `?q=` lo acota la cabecera de 8 KB |
| `REQUEST_ENTITY_GONE` en su caso natural, que empezaba a dispararse en F3.4 | F3.2 | F4.4 — **cerrado**: desde que solo se veta a un `Player`, la postulación de un pedido de veto ya no se puede retirar; el caso queda para la postulación borrada, y lo prueban los dos tests «gone application» de `ApprovalServiceIT` |
| Las siete vías de lectura de un archivo, juntas y contra el actor que no debería pasar | F2.2 | F4.4 — **cerrado**: son ocho desde que todo admin abre la biblioteca; cada una tiene su celda negativa en `FilesCatalogsRoleMatrixIT`, también con el vetado, la mesa borrada y la nunca pública |
| La pausa reagendando al reanudar y el veto de un `Secondary` resuelto por el `Primary`, recorridos en el navegador | F3.4 | F4.5 |
| El buscador de `/admin/tables`, si F3.3 no lo completó; el e2e de «aprobar `TableOpen` no crea mesa» acotado a `Unassigned` | F2.1, F3.2 | F4.5 — **el e2e, reescrito** el 2026-12-10: desde ADR-16 §9 comprueba que aprobar crea el `Draft` del solicitante; el buscador queda para el recorrido |
| Las dos fuentes de la bandeja que nacen vacías (`comments`, `system_feedback`) | F3.3 | **F5** — anotado a propósito |

### 2.2 Lo que ya encontró el barrido de navegación

Al dibujar los diagramas 21–24 (ADR-01 §10) se barrieron `router.tsx`, cada `Link`, `NavLink`, `navigate` y `Navigate`, `config/paths.ts`, `notificationTarget.ts`, los 131 handlers del backend contra sus llamadores y los enums compartidos. **Triados en F4.1** (§3, «Avance» de F4.1): cada fila dice adónde fue.

| Hallazgo | Evidencia |
|---|---|
| **No hay guardia de onboarding.** Solo el callback manda a `/onboarding`; cualquier otra entrada lo salta. El JSDoc de `OnboardingPage`, que afirmaba que el redirect vivía en la guardia de sesión, se corrigió al cerrar F4.0 «Documentación y conocimiento»; la guardia que falta va a M26 | `RootLayout.tsx`, `OAuthCallbackPage.tsx` — M26 |
| `/login` no redirige a quien ya tiene sesión | `LoginPage.tsx` — M27 |
| ~~`/admin` a secas pinta el layout con un `Outlet` vacío: ni índice, ni redirect, ni 404~~ — **resuelto en §2.3** (ADR-20 §2, §3) | `router.tsx` |
| ~~`TableChangesRequested` y `TableApproved` caen en la pestaña Candidatos, aunque el comentario promete la de estado (ADR-18 §3)~~ — **resuelto en §2.4**: la pestaña Estado ya no existe y las decisiones están en el aviso, visible desde cualquier pestaña (ADR-21 §10) | `notificationTarget.ts` |
| Un `PlayerBan` resuelto manda al co-master a `/player/profile`; un `TablePause` resuelto manda al master a la vista de jugador de su mesa | `notificationTarget.ts` — M4 |
| ~~Las pestañas del master enlazan a `/player/users/:id`~~ (desde `f3ab165` abren un diálogo: M23), y el `UserMenu` manda a `/player/profile` a una cuenta que solo es admin: cruces de contexto | `UserMenu` — M30 |
| ~~Ninguna de las siete pantallas de admin tiene un `Link` hacia afuera~~ — **quedó viejo**: hoy enlazan tablas, usuarios, catálogos y los detalles; siguen sin salida la bandeja, los pedidos y `/admin/files` | `routes/admin/*` — M24 |
| Las filas de `/player/history` no enlazan a la mesa terminada | `PlayerHistoryPage` — M24 |
| `/my/files` se esconde sin biblioteca: una cuenta solo admin u owner no tiene puerta | `UserMenu` — por diseño (ADR-14 §5), no es hallazgo |
| Tres builders de `paths.ts` sin llamador; ~~las constantes de patrón que el router ignora aunque el JSDoc diga que son para él~~ (resuelto en §2.4, ADR-19 §10); `helpPlayers`/`helpMasters`/`helpAdmins` sin ruta; tres URL escritas a mano | `config/paths.ts`, `NotificationBell`, `api/client.ts`, `devApi.ts` — M31 |
| Dos tipos del frontend que no coinciden con lo que devuelve el backend: `requestBlock` tipado `void` (devuelve `ApprovalRequestDetailResponse`) y `banRequestsApi.approve` tipado `UnreadBody` (devuelve `RegistrationResponse`) | `registrationsApi.ts`, `approvalsApi.ts` — M16 |
| **El texto de la postulación no lo muestra ninguna pantalla**: se pide, se guarda como texto plano (ADR-03 §8) y el master no lo lee en ningún lado | `ApplyToTableDialog`, `MasterTableCandidatesTab` — **bug**, se corrige en F4 junto con M24 |
| Valores de enum que ningún código produce: `TableApprovedWithChanges`, `SubmissionStatus.Pending`, `UserStatus.Deleted`, `RegistrationFileStatus.Removed`, `SubmissionFileStatus.Deleted` | los enums del backend y sus espejos — M31 |
| ~~**117 alertas de Dependabot** en la rama por defecto (6 críticas, 59 altas)~~ — **triadas en F4.4 «Seguridad»**: de 146 abiertas, 124 son de `legacy/` (no se despliega), 0 de `backend/` y 22 de `frontend/`, todas resueltas con parches o minors; queda `picomatch` ≤ 4.0.7, sin versión corregida, que no aplica | aviso de GitHub al hacer push; el 2026-10-24 ya eran 133 (5 críticas, 65 altas) |
| ~~**Los diagramas ER quedaron atrás de las migraciones.**~~ — **resuelto en F4.0 «Documentación y conocimiento»**: el ER de `arquitectura` §4.3 tiene todas las tablas, el `11` suma `user_role_changes` y `user_status_changes` (V11) y el `13`, `registration_status_changes` (V12); la tabla de migraciones del DDL llega a V14 | `historia-y-er.md`, `docs/diagramas/11`, `13` |
| `er-diagram-sync` pedía que el DDL «refleje el estado final acumulado», pero el DDL es el `V1__baseline.sql` literal más una tabla de migraciones. Corregido en F4.0 | la skill |

### 2.3 Cambios de la revisión mano a mano

**Registro vivo** de lo que el usuario cambia mientras recorre las pantallas. Cada fila ya viene triada —casi siempre como **decisión nueva**, porque lo que se corrige es una regla que nadie había cuestionado— y lo estético queda además en la skill `diseno`, donde se lee antes de construir la próxima pantalla. Una fila nueva por cambio; lo que cambia de nuevo se tacha y se agrega, no se reescribe.

| Cambio | Triaje | Dónde quedó |
|---|---|---|
| **Cada contexto se cierra a quien no lo tiene y lo devuelve a su home**, sin mostrar un 403: un Player que escribe `/admin/users` o `/master` vuelve a `/player`; una cuenta solo-master que escribe `/player` vuelve a `/master`. `/master/tables/new` sin el rol `Master` vuelve a `/master`. Sin ningún contexto, `/` explica en vez de hacer bucle | Decisión nueva: **ADR-20 §2**, corrige ADR-20 §1 y ADR-20 §2 | `RequireContext` en los tres layouts; `diseno` §2; skill `arquitectura` §3.1.6 |
| **`/admin` es la home de Admin**: bienvenida sin métricas, donde cae un admin al entrar, primer ítem «Inicio» de la nav | Decisión nueva: **ADR-20 §3**, corrige la home de F3.3 | `AdminHomePage`; sitemap de `diseno` §2; diagrama 24 |
| **Paginación de las tablas de trabajo**: tira numerada compacta, «Ir a…» para saltar de la 1 a la 900, y «Por página» con 10 · 25 · 50 · 100 en `?size=` | Decisión nueva: **ADR-21 §11**, precisa ADR-04 §6 | `PaginationControls`; skill `diseno` §5 «Listas de trabajo»; `design/build.py` |
| **Acciones de fila como íconos con tooltip** en las seis tablas de admin, con un vocabulario de íconos fijo | Decisión nueva: **ADR-21 §11** | `IconAction` en cada `renderActions`; skill `diseno` §5 «Listas de trabajo»; `design/build.py` |
| **Las acciones de fila van en una línea, sin wrap, y un patrón de estilo tiene nombre**: cambiar el contenedor de `/admin/users` no cambiaba las otras tablas porque cada pantalla escribía el suyo. Se nombraron `.row-actions` (que ponen `DataTable`, `CollapsibleSection` y `FileCard`), `.page-title`, `.section-title`, `.section-label`, `.list-divided`, `.list-divided-bare`, `.inline-error` y `PageHeader`, y se barrió todo el frontend | Decisión nueva: **ADR-21 §5** | `styles/base.css`, `components/PageHeader.tsx`; skill nueva `diseno` §5.c; `design/build.py` |
| **La arquitectura es una sola skill**, que incluye el modelo de datos, el testing, la documentación con Javadoc/JSDoc y los procedimientos | Decisión nueva: **ADR-01 §5** | skill `arquitectura`; `CLAUDE.md`, `entorno-local` §6 |

**Consecuencias de ADR-20 §2, para triar en F4.1** — dos cruces de contexto de §2.2 que antes llevaban a una pantalla del prefijo ajeno y ahora **redirigen**:

- El `UserMenu` manda a `/player/profile` también a una cuenta sin `Player` (solo admin, solo master): el perfil propio queda inalcanzable para ella.
- ~~Las pestañas Candidatos y Jugadores del master enlazan a `/player/users/:id`~~ — **ya no**: desde `f3ab165` abren `PersonSummaryDialog` (M23). El e2e en rojo falla porque busca el enlace, no por este redirect. **Esto rompe ADR-10 §1 para ese master** —ver el perfil de quien se postuló a su mesa— y lo fija en rojo el e2e `profile-visibility.spec.ts` (el paso del master que abre al candidato), que se deja sin tocar a propósito hasta decidir dónde vive el perfil.

Las dos piden lo mismo —que el perfil deje de colgar del contexto Jugador o que cada contexto tenga el suyo— y es una decisión, no un bug.

**Deuda de estilo que dejó a la vista ADR-21 §5, para triar en F4.1**: `text-[11px]` en `WizardSteps` y `text-[10px]` en `WeeklyScheduleGrid` (los de `NotificationBell` se corrigieron en `34884c2`) son valores sueltos fuera del `@theme` (regla dura 18) — o se agrega el tamaño a `design/build.py`, o se usa `text-xs`. **Triado en F4.1: M32.**

### 2.4 Lo que encontró la auditoría de las ADRs

El 2026-10-20, tres agentes `auditor-conocimiento` contrastaron las 24 ADRs con el código (89 hallazgos). Lo crítico —producción arrancaba con el secreto JWT de desarrollo— se corrigió en el acto (`1ebd72f`), y el texto que mentía, en `afb16f1`. **Lo que quedó se resolvió el mismo día**: los cinco bugs B1–B5, uno nuevo (B6: una mesa que nunca fue pública se leía por id) y las diecisiete decisiones D1–D17, aprobadas por el usuario, en `bbca625`, `def5f07`, `27e6d0a` y `34884c2`. Cada decisión vive ahora en su ADR, con su regla en la skill:

| Dónde | Decisiones |
|---|---|
| ADR-02 §3 | D1 — un espejo a mano por cada `…Response` (regla dura 6) |
| ADR-19 §1, §6, §10 | D5 — la raíz importa el barrel de una feature, la ayuda solo `import type`; D6 — el diálogo es dueño de su formulario; D2 — el router escribe segmentos, `paths.ts` los enlaces |
| ADR-21 §7, §10 | D14 — sin *sheet* en móvil; D3 — `MasterTableStatusNotice` y la pestaña Historial del master |
| ADR-10 §5 | D7 — sin karma en ninguna respuesta hasta F5 |
| ADR-12 §3, ADR-06 §4 | D8 — propone quien escribe una mesa (cierra B2) |
| ADR-08 §2, ADR-06 §8 | D9 — la agenda se mide contra todos los masters, `MASTER_SCHEDULE_CONFLICT` |
| ADR-07 §1 | D10 y B6 — el admin ve los `Draft`; lo nunca público es `404` para el resto |
| ADR-05 §6 | D12 — enlaces solo `http(s)` |
| ADR-03 §8 | D13 — el texto de la postulación es plano |
| ADR-18 §2 | D15 — la campana hace polling de 60 s; D16 — el `staleTime` del cliente es la política |
| ADR-09 §7 | B1 — la marca «ya te postulaste» la calcula el servidor |
| «Abierto» de `docs/adr/README.md` | D17 — `Confirmed` de `comment_drafts` (F5) y el estado del job de Temporadas (fase 2) |

D4 (`TestLoginController` sin repositories) y D11 («Ver más» en notificaciones y mis mesas, ADR-04 §6) eran código que no cumplía una regla vigente, y la regla no cambió.

**Queda abierto**: cinco e2e que fallan igual en `2ba6c5e`, antes de este trabajo. Una ya tenía explicación: `profile-visibility.spec.ts:102` se dejó en rojo a propósito en §2.3, porque ADR-20 «Navegación, contextos y ayuda» §2 «Cada contexto se cierra a quien no lo tiene» devuelve a `/master` al master sin `Player` que abre un perfil, y espera la decisión de dónde vive el perfil. **F4.1 corrigió la causa**: falla porque busca un enlace que desde `f3ab165` es un diálogo (M23). Las otras cuatro están **para triar**: `admin-requests.spec.ts:149`, `admin-users.spec.ts:95`, `master-dashboard.spec.ts:67` (el co-master quitado debería ver «No tenés permiso») y `profile-visibility.spec.ts:159` (no encuentra el encabezado «Asistencia» en el perfil que abre el admin).

### 2.5 La reunión con el cliente del 2026-10-21

El usuario le mostró al cliente lo construido en F1–F3. La grabación tiene dos pistas, cada una con una sola voz: en una está el cliente, que revisa y corrige, y en la otra el usuario, que hace la demo. A la mitad, revisaron juntos [StartPlaying](https://startplaying.games/search) como referencia **para rescatar ideas, no para copiar su vista**. Las tareas van separadas por quién las dijo: **C**, el cliente; **U**, el usuario; **S**, lo que se rescata de StartPlaying; y **P**, las preguntas que quedan para el cliente.

Cada fila ya viene triada con las tres categorías de §3. Casi todo es **decisión nueva**, porque el cliente corrige reglas que nadie había cuestionado. Las decisiones **no están escritas en sus ADRs todavía**: cada una pasa por `escriba-adr` cuando el usuario la confirme y, si depende de una P, cuando el cliente la responda.

**Orden sugerido**, porque las de la agenda se encadenan:

1. C1, S1, C2 con S2, y C3: agenda, frecuencia, duración y cupo.
2. C8 a C10: primera clase.
3. C11 y U8: cierre con revisión.
4. C13 y U1: zona horaria.
5. C7: idioma.
6. El resto.

**Los bugs, siguientes en F4.5 «La revisión mano a mano»**, cada uno con su test de regresión (regla dura 7 «Toda regla de negocio nueva llega con su test»): C14, U2, U3 y U10. U4, U5 y U8 se anotaron como bugs, pero al contrastarlos con el código resultó que no lo son, o no del todo (ver «Dudas y puntos por afinar»).

#### Lo que pidió u observó el cliente

| # | Tarea | Qué hay hoy | Triaje |
|---|---|---|---|
| C1 «La agenda manda sobre la fecha de inicio» | Primero se define la agenda, y el selector de fecha de inicio ofrece solo los días que caen en ella: si se juega los lunes, la mesa no puede empezar un martes | El form no cruza `start_date` con los días de la agenda (`MasterTableCreatePage.tsx`, `schemas.ts`); el service toma el primer slot posterior | Decisión nueva: ADR-08 «Agenda, sesiones y asistencia», con la validación en el backend y en el schema zod |
| C2 «Duración abstracta en vez de sesiones planeadas» | En vez de "sesiones planeadas", una **clase de duración**: One-shot (1–2 sesiones), Corta (4–6), Mediana (hasta unos 6 meses, ~24 sesiones) y Larga (más de 6 meses), más un texto opcional del tipo "de 1 a 4 sesiones aprox." | Solo `total_sessions` (`GameTable`), y es el que decide cuándo termina la mesa | Decisión nueva: ADR-07 «Mesas: ciclo de vida» y ADR-08 «Agenda, sesiones y asistencia» §3 «Las sesiones se materializan como filas» — sin `total_sessions`, falta decidir hasta dónde se generan las sesiones (ver S2) |
| C3 «Cupo mínimo y máximo» | La mesa tiene mínimo y máximo. Al llegar al mínimo, el master puede **cerrar las postulaciones** y aceptar cualquier número entre el mínimo y el máximo | Solo `max_players` | Decisión nueva: ADR-07 «Mesas: ciclo de vida» §5 «El cupo es `max_players`» y ADR-09 «Postulaciones y veto» §3 «Al llenarse el cupo, los candidatos restantes se rechazan» (el cierre manual) |
| C4 «Preview de archivos» | Al darle «usar» a un archivo de la biblioteca, el master tiene que poder verlo antes, porque no recuerda qué tiene | No hay preview, el archivo solo se descarga (`FilePicker.tsx`, `FileController`) | Decisión nueva: ADR-14 «Archivos: lectura y bibliotecas» §2 «Leer un archivo pasa por una sola puerta». Falta decidir qué tipos se previsualizan (¿imagen y PDF?) — **Hecho** el 2026-11-23 (`cf21fae`): imágenes y PDF se previsualizan desde toda lista de archivos, y el resto solo se descarga. ADR-14 «Archivos: lectura y bibliotecas» §2 |
| C5 «Peticiones divididas por destinatario» | La lista de peticiones se separa en las de candidatos y las de jugadores. El form lo aprobó tal como está | `TaskAudience` ya distingue `Candidates`, `Players` y `Single`; la lista no agrupa | Ajuste de UI en F4.5 «La revisión mano a mano»: agrupar por audiencia — **Hecho** el 2026-11-23 (`cebc495`): dos secciones, Candidatos y Jugadores; las de una sola persona (`Single`) van con los jugadores |
| C6 «"Lo que espera tu respuesta" no se entiende» | Confunde la etiqueta de arriba a la izquierda, junto a «Mis mesas» | `locales/es/master.json`, `help.json` | Entra en C7 — **Hecho** con C7 |
| C7 «El español está mal» | Hay que pasar todos los textos a un español correcto | No es español de España, como creyeron en la reunión: es **voseo rioplatense** («tenés», «agregá», «podés») | Decisión nueva: ADR-23 «Textos e idiomas» §2 «Hay dos idiomas» fija la variante, y se barre `frontend/src/locales/es/*.json`. Depende de P5 — **Hecho** el 2026-11-24 (`66b932e`): español latinoamericano tuteado, ADR-23 «Textos e idiomas» §2 |
| C8 «Ocultar el master es una configuración de la mesa» | Toda mesa tiene sus configuraciones, y una de ellas es **no mostrar el nombre del master a los candidatos**: cualquier master puede activarla y en primera clase va siempre activa. El nombre se ve recién al ser jugador | El tipo `FIRST_CLASS` no cambia ningún comportamiento; las respuestas de lista llevan siempre `primaryMaster` (`GameTableSummaryResponse`) | Decisión nueva: ADR-07 «Mesas: ciclo de vida» y ADR-06 «Roles y alcance». **Es de seguridad**: el nombre se omite en el backend, no se esconde en la UI, y pasa por `revisor-seguridad`. Depende de P1 |
| C9 «Primera clase con o sin master, y pedirla» | Una mesa de primera clase la crea un admin, sin master o asignándolo, o la crea un master que pide "quiero que sea de primera clase" al mandarla a revisión, y el admin decide si va | Crearla sin master y asignar existe (ADR-06 «Roles y alcance» §7 «Un admin crea una mesa sin ser su master»); no hay forma de pedir primera clase | Decisión nueva: ADR-07 «Mesas: ciclo de vida» y ADR-16 «Pedidos con aprobación y bandeja» |
| C10 «Vista del jugador más sencilla» | El jugador ve dos grupos: **mesas públicas**, de cualquier master, y **mesas de primera clase** | El explorador no filtra por tipo (`GameTableSearchField`) | Decisión nueva: ADR-22 «Buscadores», con la pantalla en la skill `diseno` §4 |
| C11 «Finalizar también pasa por revisión» | Finalizar pide motivo y revisión del admin, "por si alguien la finaliza solo para no pedírselo al admin" | Se finaliza directo y sin motivo (`GameTableService`) | Decisión nueva: ADR-07 «Mesas: ciclo de vida» §1 «La mesa tiene una máquina de estados formal», con el patrón de §2 «La pausa del master necesita aprobación» — **Decidido el 2026-12-11**: el `Primary` pide finalizar (`request-finish`, con motivo) y la mesa pasa a `FinishRequested` con un pedido `TableFinish`; aprobarlo la lleva a `Finished`, y rechazarlo, de vuelta a `InProgress`. Un admin finaliza directo. ADR-07 «Mesas: ciclo de vida» §13 «Finalizar y cancelar una mesa pública los pide el `Primary` y los decide un admin», ADR-16 «Pedidos con aprobación y bandeja de admins» §1 |
| C12 «Se califica al terminar, también si se cancela» | Al finalizar **y al cancelar**, los jugadores pueden calificar la mesa | Comentarios y karma son de F5 «Comunidad», y ADR-11 «Comentarios, karma y feedback» §4 «Una mesa cancelada no genera comentarios ni mueve karma» dice lo contrario | Alcance de F5 «Comunidad» **y** decisión nueva que corrige ADR-11 §4. Depende de P3 |
| C13 «País y zona horaria los elige el usuario» | La del navegador no sirve: falla con una VPN. El usuario elige su país, que se muestra con su bandera, y su zona; el selector pone primero las zonas de ese país, y la zona se puede cambiar si vive en otro lado. El país sirve para que los demás vean de dónde es sin mirar la zona | Existe `users.country`; no hay zona en el perfil, solo la del navegador (`lib/date.ts`) | Decisión nueva: ADR-10 «Perfiles» §4 «Nombre, país y zona horaria se piden la primera vez en un onboarding bloqueante, y después se editan en la configuración del perfil» y ADR-08 «Agenda, sesiones y asistencia» §1 (la zona del perfil manda sobre la del navegador), con su migración — **Decidido el 2026-12-11**: `users.time_zone` (IANA, `V20__user_time_zone.sql`), pedida en el onboarding junto con el país con la del navegador como sugerencia, editable en el perfil y privada de su dueño; cada persona ve las horas en su zona, y sin zona guardada, en la del navegador. ADR-10 «Perfiles» §8 «La zona horaria la elige cada persona, es privada, y con ella ve todas las horas» y §4 «Nombre, país y zona horaria se piden la primera vez en un onboarding bloqueante, y después se editan en la configuración del perfil», ADR-03 «Modelo de datos y persistencia» §6, ADR-08 «Agenda, sesiones y asistencia» §1 y ADR-19 «Arquitectura del frontend» §7 |
| C14 «El doble modal» | Error clásico: al cerrar la confirmación se cierra también el modal de abajo. Pide interceptar el cierre y preguntar "¿seguro que quieres salir?", **sin** guardar borradores | `FormDialog` abre un `ConfirmDialog` encima | Bug: reproducirlo, test de regresión y corregirlo en `FormDialog` — **Hecho** el 2026-11-22. Se reprodujo en el navegador real cerca de 1 de cada 20 veces. Ocurre cuando se hace clic en el overlay de una confirmación mientras todavía está animando su entrada. La confirmación la dibuja `ConfirmDialogProvider` en la raíz de la app, fuera del árbol del form, así que Radix no toma ese clic como «adentro» del form. La única defensa que queda es la comparación de índices de capa, que se actualiza en un efecto y pierde la carrera. El form recibe el clic como un clic afuera y hace una de dos cosas. Si no estaba sucio, se cierra. Si estaba sucio, su propio «¿Salir sin guardar?» reemplaza a la confirmación que estaba en pantalla, y la promesa de la primera queda sin resolver. El arreglo: el provider publica si hay una confirmación abierta (`useConfirmOpen`), y `FormDialog` ignora todo pedido de cierre mientras la haya. Un test de `FormDialog.test.tsx` cubre esa regla, y 120 vueltas en el navegador quedaron sin un solo cierre de más |
| C15 «Despliegue» | En Linux, Ubuntu en concreto; la base le da igual. Quiere CI/CD | ADR-02 «Stack, herramientas y despliegue» §5 deja la topología de producción sin decidir; el usuario pensaba en Terraform sobre Oracle Cloud | Decisión nueva: ADR-02 §5, con Ubuntu como destino y el pipeline |
| C16 «Tags y temas separados», a futuro | "Tal vez después" separar los tags en tags y temas, con la misma lógica y otra clasificación | Una sola lista, sin categoría ni descripción | Decisión nueva: ADR-12 «Catálogos» §1 «Hay tres catálogos». Se trata junto con S6 — **Hecho** el 2026-11-24 (`297735b`), junto con S6: ADR-12 «Catálogos» §10 «Los tags tienen categoría y definición, y son del grupo» |

**Lo que el cliente aprobó sin cambios**:

- La mesa nace en borrador y nadie la ve hasta que se manda.
- El form de peticiones, con fecha límite y el aviso de que no pasa nada si vence.
- Las mesas sin master.
- El rol dinámico: todos son jugadores de base, master es quien dirige una mesa, y aparte está el permiso de crear mesas (la regla dura 17 «El rol no es la pertenencia»).
- El polling de notificaciones y el indicador de conexión.
- El botón «Cómo funciona».
- El login con Discord.

#### Lo que el usuario reconoció como pendiente en la demo

| # | Tarea | Triaje |
|---|---|---|
| U1 «Las horas sin AM/PM y sin zona» | "Falta especificar las zonas horarias, que no marque AM/PM": cada hora se muestra con su zona y en el formato del idioma | Bug de UI en F4.5 «La revisión mano a mano»; qué zona se muestra depende de C13 — **Decidido el 2026-12-11**: toda hora en reloj de 12 horas con su marca de mañana o tarde, en los dos idiomas, y con la abreviatura de la zona, vía `Intl`. ADR-23 «Textos e idiomas» §5 «Toda hora se escribe en reloj de 12 horas y con la abreviatura de su zona» |
| U2 «El seguimiento de la revisión sale en UTC» | En el seguimiento de la revisión, la fecha no se pasaba a la zona local | Bug: encontrar dónde se formatea sin `lib/date.ts`, con su test — **Hecho** con M1 «Las horas sin zona». El 2026-11-22 se verificó que ningún archivo fuera de `lib/date.ts` parsea con `new Date(…)` una fecha que viene del backend |
| U3 «Un botón que no hace nada» | En los archivos de la mesa | Bug: identificarlo en el recorrido |
| U4 «Archivos publicados» | Falta definir la sección «publicados», que según el cliente son los archivos que publican los admins | **Ya está diseñado**: es ADR-14 «Archivos: lectura y bibliotecas» §7 «La biblioteca de la plataforma solo tiene lo de la plataforma», y salió vacío porque no había nada publicado. A lo sumo, sembrar un archivo publicado en los datos de prueba |
| U5 «Lo que parecía legacy en pantalla» | En la reunión se dijo que «De mesa / Petición del master / Solicitud de jugador» y una «lista» de las peticiones venían del legacy | **No es legacy**: son los cajones de ADR-14 «Archivos: lectura y bibliotecas» §4 y §5 (`files.json` → `category`), usados como filtro. Y el form de peticiones ya acepta varios archivos. Queda como duda, no como bug |
| U6 «La petición no muestra su detalle sin editarla» | Mostrar más del contenido de la petición sin entrar a editarla, y ocultar el botón según el estado | Ajuste de UI en F4.5 «La revisión mano a mano» — **Hecho** (`cebc495`, `171be55`): la fila expandida muestra la descripción, la fecha límite y los archivos adjuntos, y una petición cerrada ya no ofrece editar. ADR-15 «Peticiones de la mesa» §6 |
| U7 «La pantalla de revisión está mezclada» | Lo que ve el admin al revisar se mezcla con una solicitud y hay que reordenarlo | Ajuste de UI en F4.5 «La revisión mano a mano» |
| U8 «Cancelar una mesa en curso sin motivo» | Una mesa en progreso se canceló sin justificación, y no debía. La regla que propuso el usuario: en `Draft` y `Preparation` se cancela libre; desde `Opened` o `InProgress`, con motivo y revisión del admin, porque ahí es fuerza mayor. Además, una mesa cancelada seguía apareciendo en la lista | Decisión nueva en ADR-07 «Mesas: ciclo de vida» §1: la revisión del admin al cancelar. **Probablemente no hay bug**, porque el motivo ya es obligatorio (`ChangeTableStatusRequest`, `@NotBlank`) y en la grabación el cliente dice «pero ahí pusiste la justificación»; lo que faltaba era la revisión. Se trata junto con C11 — **Decidido el 2026-12-11**: el `Primary` cancela directo en `Preparation` y `ChangesRequested` (un `Draft` se borra, y `Unassigned` la cancela un admin); desde `Opened`, `InProgress` o `Pause` pide (`request-cancel`, con motivo), la mesa pasa a `CancelRequested` con un pedido `TableCancel`, y un rechazo la devuelve al estado del que salió. Un admin cancela directo. ADR-07 «Mesas: ciclo de vida» §13 «Finalizar y cancelar una mesa pública los pide el `Primary` y los decide un admin», ADR-16 «Pedidos con aprobación y bandeja de admins» §1 — **Decidido también el 2026-12-13**: la cancelación directa de un admin deja `Rejected` el pedido pendiente (ADR-07 §13, ADR-16 «Pedidos con aprobación y bandeja de admins» §1 «Pedir y aprobar es un solo mecanismo, con justificación obligatoria»), y finalizar un admin que no dirige la mesa avisa `TableFinishedByAdmin` a sus masters (ADR-18 «Notificaciones y tiempo real» §3 «Notifica lo que alguien tiene que saber y no tiene otra forma de enterarse», ADR-06 «Roles y alcance» §8) |
| U9 «Pedir ser master y pedir una mesa» | Son dos pedidos distintos, y falta el flujo desde el jugador: uno sin el rol `Master` no tiene cómo crear una mesa | `MasterGrant` ya otorga el rol al aprobarse; `TableOpen` se registra, pero aprobarlo no produce nada (`ApprovalService`). Verificar la UI del jugador y decidir qué produce aprobar `TableOpen` (ADR-16 «Pedidos con aprobación y bandeja») — **Hecho** el 2026-11-24 (`297735b`): aprobar `TableOpen` crea un `Draft` a nombre del solicitante, sin darle el rol. ADR-16 «Pedidos con aprobación y bandeja» §9. Lo fija `admin-requests.spec.ts` desde el 2026-12-10 |
| U10 «Algo se ve mal en el tema claro» | Durante el flujo de solicitudes | Bug visual: corregirlo con tokens (regla dura 18 «Ningún texto ni valor de estilo suelto») |
| U11 «Las métricas y los logs del Owner» | El Owner es el único que crea admins, y un admin no puede actuar sobre otro. Falta preguntarle al cliente qué quiere medir: uso del sistema, logs del servidor | Alcance de F6 «Operación». Depende de P2 |
| U12 «Selección múltiple con Shift» | Para borrar varios a la vez. El hook existe en `hooks/`, sin usar | Decisión nueva chica: ADR-21 «Diseño visual e interacción» §11 «Una lista de trabajo actúa con íconos por fila» (dónde aplica) — **Hecho** el 2026-11-23 (`cf21fae`): en las tres listas de archivos. ADR-21 «Diseño visual e interacción» §14 |
| U13 «Un catálogo de sistemas para probar» | Usar la lista de sistemas y plataformas de StartPlaying como datos de prueba | Tarea: sembrarla en `TestDataService`, no en una migración — **Hecho** el 2026-11-23 (`1e3dee7`): solo datos de prueba, bajo el perfil `test` |
| U14 «Notificaciones push» | No hay service worker: hoy todo es polling | Alcance de F6 «Operación» (ADR-18 «Notificaciones y tiempo real» §2 «El tiempo real es WebSocket + STOMP») |

#### Lo que se rescata de StartPlaying

Revisado en el sitio el 2026-10-21.

| # | Qué hace StartPlaying | Para nosotros |
|---|---|---|
| S1 «Frecuencia» | La tarjeta dice `Weekly / Thursday - 12:00 AM CST`; también hay `Biweekly` (cada dos semanas) y `Once` (una sola sesión) | Hoy todo es semanal (`TableSessionService.occurrencesFrom`, `plusWeeks(1)`). Decisión nueva en ADR-08 «Agenda, sesiones y asistencia»: semanal, quincenal o única |
| S2 «Cómo termina» | `Campaign Length / 9–15 Sessions` (un rango, no un número), `Session Duration / 3 hours`, y la próxima fecha con su número: `Oct 22 / Session 12` | Encaja con C2: la clase de duración más un rango opcional. El número de sesión se calcula, y la mesa termina cuando el master la finaliza (C11), no al llegar a un número |
| S3 «Cupo y arranque» | `3 NEEDED TO START`, `2 SEATS LEFT` y `0 / 6 Seats Filled`; "la partida empieza cuando se sumen 3 jugadores" | Es como se ve C3. Los lugares que quedan se calculan, sin columna nueva (`GameTableCard`) |
| S4 «Estado en el buscador» | El filtro *Status* separa las listas para jugar de las que todavía buscan el mínimo | Sale de C3 |
| S5 «Tipo de juego» | One-Shot, Campaign y Play by Post (por texto, asíncrono) | *Play by post* entra como plataforma («Por texto») o como tipo de mesa; se decide con C2 |
| S6 «Catálogos con categoría y definición» | Temas (Anime, Cosmic Horror…), estilos de juego con su definición, content warnings, herramientas de seguridad, idioma, experiencia y edad (18+) | Con C16: los tags llevan **categoría** y **descripción** (ADR-12 «Catálogos»). Los content warnings y el nivel de experiencia son lo que más se rescata — **Hecho** con C16 (`297735b`) |
| S7 «Plataformas» | D&D Beyond, Roll20, Foundry y Discord, cada una con su descripción | Discord, primera; al seed se suman «Por texto» y Obsidian (U13) |
| S8 «Filtros prehechos» | Chips de un clic: *Play Today*, *Few Seats Left*, *New Campaigns*, *For Beginners*, *Exclude D&D* | Ideas para C10, sin cambiar el lenguaje de ADR-22 «Buscadores» §1 «Todo buscador habla el mismo lenguaje de una línea» |
| S9 «La ficha del master» | Años jugando, partidas dirigidas, tiempo de respuesta y reseñas | Alcance de F5 «Comunidad» |
| S10 «Las secciones de la mesa» | Creación de personaje, qué esperar, equipo necesario, plataformas, seguridad y content warnings | Campos de texto de la mesa: una decisión en ADR-07 «Mesas: ciclo de vida», con cuidado de no inflar el form — **Hecho** el 2026-11-24 (`297735b`): ADR-07 «Mesas: ciclo de vida» §12 «La mesa tiene cuatro secciones opcionales de texto» |
| S11 «Lo que no se copia» | El diálogo de filtros pierde lo elegido al cerrarse (el cliente se quejó de eso), y el modelo de pago | Nuestros filtros viven en la URL y no se pierden. El precio no se pidió: queda como idea, fuera de alcance |

#### Preguntas para el cliente

- ~~**P1 «Ocultar el master»**: cuando el nombre se oculta, ¿el candidato ve un alias, algo como "Master de primera clase", o nada? (C8)~~ **Respuesta (2026-11-22): nada.** El candidato no ve ningún campo del master hasta que es jugador de la mesa.
- ~~**P2 «Las métricas del Owner»**: ¿qué quiere medir? (U11)~~ **Respuesta (2026-11-22): las tres cosas**: uso del sistema, logs del servidor y auditoría de acciones. Es de F6 «Operación».
- ~~**P3 «Calificar al cancelar»**: ¿califican todos los jugadores, o solo quienes llegaron a jugar alguna sesión? (C12)~~ **Respuesta (2026-11-22): solo quien jugó**, es decir, quien asistió a alguna sesión. Va a F5 «Comunidad» y corrige ADR-11 «Comentarios, karma y feedback» §4.
- ~~**P4 «Los datos actuales»**: dijo que hoy el sistema "es un archivo de texto plano". ¿Hay datos que migrar a la base nueva?~~ **Respuesta (2026-11-22): no hay migración**: se empieza de cero.
- ~~**P5 «La variante del español»**: ¿español de México, tuteando? (C7)~~ **Respuesta (2026-11-22): español latinoamericano.** Reemplaza al voseo rioplatense actual de `locales/es`, en la decisión de ADR-23 «Textos e idiomas» §2 «Hay dos idiomas».

#### Dudas y puntos por afinar

Lo que no quedó claro de la grabación o lo que hay que precisar antes de escribir cada decisión. Al lado de cada duda va quién la resuelve: el **cliente** (se suma a las P cuando se le pregunte), el **usuario**, o el **recorrido**, que es verificarlo en la app. Una duda resuelta se tacha y se anota la respuesta, no se borra.

**Agenda, duración y cupo (C1, C2, C3, S1–S5)**

- **C1** — Si la fecha elegida no cae en un día de la agenda, ¿el selector **oculta** esos días o el sistema **corre** el inicio al próximo día válido? Si la agenda se edita después de elegir la fecha, ¿se vuelve a validar? *Usuario.*
- **C1** — En tu parte de la grabación: «cuando seleccionas esto, la mesa ya cierra solicitudes, o sea, ya inicia». ¿Llegar a la fecha de inicio cierra las postulaciones solo, o el cierre es siempre manual (C3)? *Cliente.*
- **C2** — Los rangos se pisan o dejan huecos: One-shot 1–2, Corta 4–6, Mediana hasta ~24 y Larga más de 6 meses. ¿Dónde caen 3 sesiones, o 7 a 23? ¿Las clases se definen en sesiones o en meses? *Cliente.*
- **C2** — ¿La lista de clases es fija (un enum en el código) o la configura un admin (`system_settings`, ADR-17 «Configuración del sistema y auditoría»)? *Usuario.*
- **C2 + S2** — Sin `total_sessions`, ¿hasta dónde se generan las filas de sesión? Opción: una ventana móvil (las próximas N semanas) que se renueva sola. ¿Y `total_sessions` desaparece o queda opcional para quien sí sabe cuántas son? *Usuario.*
- **C2** — El texto libre ("de 1 a 4 sesiones aprox."), ¿es opcional? ¿Reemplaza a la clase o la acompaña? *Cliente.*
- **C3** — ¿El mínimo es obligatorio? Hoy el máximo puede ser `null` (sin tope); ¿se admite un mínimo sin máximo? *Usuario.*
- **C3** — Cerrar las postulaciones, ¿se puede deshacer? ¿Cerrarlas rechaza a los candidatos que quedan, como pasa hoy al llenarse el cupo (ADR-09 «Postulaciones y veto» §3)? *Cliente.*
- **C3** — Si un jugador se va y la mesa queda por debajo del mínimo, ¿pasa algo, o es solo informativo? ¿Una mesa puede arrancar (`InProgress`) sin llegar al mínimo? *Cliente.*
- **S1** — ¿La frecuencia es de la mesa entera o de cada franja (los lunes semanal, los jueves quincenal)? Lo simple es de la mesa. ¿Hace falta mensual? *Cliente.*
- **S1** — En una quincenal, ¿qué semana es la "1"? Lo natural: la de la fecha de inicio. *Usuario.*
- **S1** — El choque de agendas (ADR-08 «Agenda, sesiones y asistencia» §2 «Dos compromisos chocan si sus intervalos se solapan en la semana UTC») hoy mide sobre una semana. Dos quincenales en semanas alternas no chocan de verdad. ¿Se acepta el falso positivo o se mide sobre dos semanas? *Usuario.*
- **S2** — El contador `Session 12`, ¿cuenta las sesiones jugadas o las programadas? *Usuario.*
- **S5** — Una mesa por texto (*play by post*) no tiene horario, y ADR-07 «Mesas: ciclo de vida» §3 «Una mesa no se crea sin decir qué, dónde y cuándo» exige el «cuándo». ¿Se admite una mesa sin agenda? *Cliente.*

**Primera clase y visibilidad del master (C8, C9, C10)**

- **C8** — El cliente habló de «Table Settings», las configuraciones de la mesa, y de que «son roles que activan ciertas características». ¿Qué otras configuraciones hay, además de ocultar al master? ¿Qué otras características activa la primera clase? *Cliente.*
- **C8** — ¿"Candidatos" incluye a cualquiera que mira el explorador sin postularse? Se asume que sí: el nombre lo ve solo un jugador de la mesa. *Cliente.*
- **C8** — ¿También se ocultan los co-masters (`Secondary`)? ¿Y el enlace al perfil del master, su nombre en las notificaciones al candidato y en la postulación rechazada? *Cliente.*
- **C8** — Un jugador que deja la mesa, ¿deja de ver el nombre? El admin lo ve siempre (ADR-06 «Roles y alcance» §8). *Usuario.*
- **C9** — Si el admin rechaza la primera clase pero la mesa está bien, ¿se publica como mesa normal o vuelve a cambios solicitados? ¿Una mesa normal se puede pasar a primera clase después? *Cliente.*
- **C10** — ¿Dos listas separadas, dos pestañas, o una lista con un filtro por tipo? ¿La primera clase se destaca visualmente? *Usuario*, con la skill `diseno`.

**Cierre de la mesa y calificación (C11, C12, U8)**

- ~~**C11 + U8** — ¿Hacen falta estados nuevos (`FinishRequested`, `CancelRequested`), como existe `PauseRequested`? Si el admin rechaza, ¿la mesa sigue como estaba? *Usuario.*~~ **Respuesta (2026-12-11):** sí, los dos estados, y el rechazo vuelve al estado anterior. ADR-07 «Mesas: ciclo de vida» §13 «Finalizar y cancelar una mesa pública los pide el `Primary` y los decide un admin».
- ~~**U8** — ¿Desde qué estado exacto cancelar pasa a necesitar revisión? Tu propuesta: libre en `Draft` y `Preparation`, con revisión desde `Opened`. ¿Y `Unassigned` y `ChangesRequested`, que hoy también se cancelan? *Usuario.*~~ **Respuesta (2026-12-11):** desde `Opened`; `Unassigned` y `ChangesRequested` se cancelan libres, el primero solo por un admin. ADR-07 §13.
- **U8** — «La de Star sigue apareciendo»: ¿en qué lista? Las mesas canceladas están a propósito en el Historial (`HISTORY_STATUSES`), y puede que fuera eso. *Recorrido.*
- **C12** — **La duda más grande**: "calificar la mesa", ¿es una calificación de la mesa o del master (estrellas, reseña), o son los comentarios y el karma de ADR-11 «Comentarios, karma y feedback», que evalúan **a personas** con las que se jugó? Son modelos distintos. *Cliente.*
- **C12** — Si se califica al cancelar, ¿mueve karma? ADR-11 §4 dice que no justamente para que una cancelación no castigue. *Cliente* (es P3).

**Zona horaria y horas (C13, U1, U2)**

- ~~**U1** — «Que no marque AM/PM», ¿significa que **falta** el AM/PM o que **no debe** aparecer? En México se usa el reloj de 12 horas; la otra opción es seguir el formato del idioma. *Usuario.*~~ **Respuesta (2026-12-11):** falta el AM/PM: 12 horas en los dos idiomas. ADR-23 «Textos e idiomas» §5.
- ~~**C13** — ¿La zona se pide en el onboarding junto con el país (ADR-10 «Perfiles» §4), con la del navegador como sugerencia, o se elige después en el perfil? *Usuario.*~~ **Respuesta (2026-12-11):** en el onboarding, con la del navegador como sugerencia, y se edita después en el perfil. ADR-10 «Perfiles» §4 y §8.
- **C13** — En una mesa con gente de varios países, ¿cada uno ve las horas en su zona, o también la zona del master como referencia (como el `CST` de StartPlaying)? *Cliente.*
- **U2** — ¿Qué pantalla exacta es el «seguimiento» de la revisión: el historial de la mesa en el lado del master o la ficha del pedido en el lado del admin? *Recorrido.*

**Archivos y peticiones (C4, C5, U3–U6)**

- ~~**C4** — ¿Qué se previsualiza? Lo razonable: imágenes y PDF dentro de la app, y lo demás (`.docx`) solo se descarga. ¿La preview va solo en «Usar» o en todos los lugares donde aparece un archivo? *Usuario.*~~ **Respuesta (2026-11-23):** imágenes y PDF, en toda lista de archivos.
- ~~**C5** — Las peticiones a una sola persona (`Single`), ¿van con las de los jugadores o en un grupo propio? *Usuario.*~~ **Respuesta (2026-11-23):** con las de los jugadores.
- **U3** — No se identifica en la grabación qué botón no hacía nada; fue justo antes de hablar de la preview, en la pantalla de archivos. *Recorrido.*
- **U5** — Ver el cajón de origen en el selector, ¿le sirve al master o lo confunde? Lo que confundió al cliente fue ver cajones de jugador («Solicitud de jugador») donde el master elige un archivo. *Usuario.*
- **U5** — El cliente dijo «ahí solo puedes utilizar uno». El form de la petición acepta varios archivos; ¿era la entrega del jugador, la postulación o el selector? *Recorrido.*
- ~~**U6** — ¿Qué se muestra de una petición sin abrirla (descripción, fecha límite, a quién va, archivos, cuántos respondieron)? ¿Qué botón se oculta y en qué estado? *Usuario.*~~ **Respuesta (2026-11-23):** descripción, fecha límite y archivos; a quién va y cuántos respondieron ya estaban en el resumen. Editar se oculta en una petición cerrada.

**Pantallas que hay que señalar (U7, U10)**

- **U7** — ¿Qué se mezcla con qué en la pantalla de revisión? En la grabación solo queda «se mezcló con una solicitud». *Usuario.*
- **U10** — ¿Qué pantalla se ve mal en el tema claro? *Recorrido.*

**Roles, pedidos y operación (U9, U11–U14, C14, C15)**

- ~~**U9** — Aprobar `TableOpen`, ¿qué tiene que producir? Opciones: un `Draft` de una sola mesa a nombre de quien la pidió, sin darle el rol `Master` (encaja con la regla dura 17 «El rol no es la pertenencia»), u otorgar el rol. *Cliente.*~~ **Respuesta (2026-11-24):** un `Draft` a nombre de quien lo pidió, sin otorgar el rol.
- **U9** — ¿El jugador ya tiene en su UI dónde pedir ser master? El backend lo soporta (`MasterGrant`). *Recorrido.*
- ~~**U12** — ¿En qué listas va la selección múltiple, y para qué acciones además de borrar? *Usuario.*~~ **Respuesta (2026-11-23):** las tres listas de archivos, y cualquier acción destructiva de fila.
- ~~**U13** — El catálogo de sistemas y plataformas, ¿es solo de prueba (`TestDataService`, perfiles `dev,test`) o el catálogo real de producción? El real iría en una migración de datos. *Usuario.*~~ **Respuesta (2026-11-23):** solo de prueba; producción arranca vacía.
- **U14** — El cliente nombró el service worker, que es notificación **del navegador**, fuera de la app. ADR-18 «Notificaciones y tiempo real» §1 dice «solo in-app», así que es otra decisión, distinta del tiempo real de §2. *Cliente.*
- **C14** — ~~En la grabación, el cliente leía algo en pantalla («esto dice que el código va a cometer un error y cuando lo cierres se va a cerrar el anterior modal»), probablemente una respuesta de Claude, no la app. Hay que reproducir el bug antes de corregirlo.~~ **Era la app**: se reprodujo y se corrigió el 2026-11-22 (ver la fila de C14). Sigue abierto: ¿hacer clic fuera de un form con datos debería cerrarlo, o solo el botón Cancelar? *Recorrido* y *usuario.*
- **C15** — ¿El servidor Ubuntu es del cliente o es una nube (Oracle)? ¿Quién paga y administra la infraestructura? ¿El CI/CD sobre GitHub Actions? ¿Hay dominio? *Cliente.*
- ~~**C16 + S6** — ¿Qué categorías arrancan (temas, estilo de juego, content warnings, experiencia, idioma, edad)? ¿Un tag puede estar en varias? ¿Quién escribe las definiciones? *Cliente.*~~ **Respuesta (2026-11-24):** ocho categorías fijas; un tag tiene una sola o ninguna; las definiciones las escribe un admin.

### 2.6 Con qué modelo se planea y se ejecuta cada tarea

Lo pide ADR-01 «Proyecto, proceso y conocimiento» §13 «Cada tarea de un plan dice con qué modelo se planea y con cuál se ejecuta»: primero se planea cada punto con el modelo de la columna «Planea», y con el plan aprobado la sesión principal, que es siempre Opus 5.5, delega la ejecución a subagentes con el modelo de «Ejecuta», en paralelo las tareas que no dependen entre sí. Fable 5.1 planea lo más complejo, Opus 5.5 lo demás, y Sonnet 5.5 ejecuta lo de volumen ya decidido. Escribir la ADR de cada decisión, con `escriba-adr`, es siempre Opus 5.5.

**La reunión con el cliente (§2.5)**

| Tarea | Planea | Ejecuta | Por qué |
|---|---|---|---|
| C1, C2 con S2, C3, S1, S3 y S4: agenda, frecuencia, duración y cupo | Fable 5.1 | Opus 5.5 el backend; Sonnet 5.5 el form y las tarjetas | Cruza ADR-07 «Mesas: ciclo de vida», ADR-08 «Agenda, sesiones y asistencia» y ADR-09 «Postulaciones y veto», cambia el modelo de datos y cómo se generan las sesiones: un error ahí corrompe el calendario de todas las mesas |
| S5: mesas por texto, sin agenda | Fable 5.1, junto con la anterior | Opus 5.5 | Toca la regla de que toda mesa dice cuándo se juega |
| C8, C9 y C10: primera clase y master oculto | Fable 5.1 | Opus 5.5 el backend, con `revisor-seguridad`; Sonnet 5.5 la vista del jugador | Es seguridad: el nombre tiene que faltar en todas las respuestas que llegan a un candidato, no solo en una |
| C11 y U8: finalizar y cancelar con revisión | Opus 5.5 | Sonnet 5.5 | El patrón ya existe —la pausa con aprobación— y se replica |
| C12: calificar al terminar y al cancelar | Fable 5.1, cuando el cliente responda P3 | En F5 «Comunidad» | Redefine el modelo de comentarios y karma de ADR-11 «Comentarios, karma y feedback» |
| C13, U1 y U2: zona horaria y formato de las horas | Opus 5.5 | Sonnet 5.5 | Una columna, un selector y pasar todo el formateo por `lib/date.ts` |
| C6 y C7: el español | Opus 5.5 (el tono y un glosario corto) | Sonnet 5.5, en paralelo por archivo de `locales/es/` | Puro volumen una vez fijada la variante |
| C4: preview de archivos | Opus 5.5 | Sonnet 5.5 | Una decisión chica sobre qué tipos se previsualizan; el resto es UI |
| C5 y U6: peticiones agrupadas y con detalle | Sonnet 5.5 | Sonnet 5.5 | Ajuste de UI ya decidido |
| C16, S6 y S10: tags con categoría y secciones de la mesa | Opus 5.5 | Sonnet 5.5 | Toca el modelo de catálogos, pero sin cruzarse con otras ADRs |
| C15: despliegue y CI/CD | Opus 5.5, cuando el cliente responda | Sonnet 5.5 | El pipeline y los scripts son volumen; dónde corre es lo que se decide |
| C14: el doble modal | Opus 5.5 (reproducir y encontrar la causa) | Sonnet 5.5 | Diagnosticar es lo difícil; el arreglo es local a `FormDialog` |
| U3 y U10: el botón que no hace nada y el tema claro | Sonnet 5.5 | Sonnet 5.5 | Encontrarlos y corregirlos, sin decisión |
| U9: qué produce aprobar `TableOpen` | Opus 5.5 | Sonnet 5.5 | Una decisión de producto con el circuito de `Unassigned` ya hecho |
| U12 y U13: selección con Shift y catálogo de prueba | Sonnet 5.5 | Sonnet 5.5 | Chicas y decididas |
| U11, U14 y S9: métricas del Owner, push y ficha del master | Se asigna al planear F5 «Comunidad» y F6 «Operación» | — | Son alcance de otra fase |

**La deuda de §2.1, por rebanada**

| Rebanada | Planea | Ejecuta | Por qué |
|---|---|---|---|
| F4.1 «El mapa de la interfaz»: estados, 375 px, temas, inglés renderizado | Opus 5.5 (el triaje) | Sonnet 5.5, recorriendo con Playwright | Mirar muchas pantallas es volumen; decidir qué es bug, no |
| F4.2 «La matriz de roles» | Opus 5.5 | Sonnet 5.5 escribe los tests de la matriz | La matriz se define una vez y los casos se repiten |
| F4.3 «Integridad»: concurrencia y `TestDataService` | Opus 5.5 | Opus 5.5 | Los IT de concurrencia contra MySQL real son sutiles: un test mal hecho pasa siempre |
| F4.4 «Seguridad» | Fable 5.1 | Opus 5.5, con `revisor-seguridad` | Seguridad, y cruza todas las vías de lectura |
| F4.5 «La revisión mano a mano» | Opus 5.5, con el usuario | Sonnet 5.5 para los cambios que salgan | Es una conversación; lo que se decide en ella después es UI |
| Crear y editar una mesa con bloques compartidos | Opus 5.5 | Sonnet 5.5 | Elegir los bloques es diseño; moverlos es volumen |
| Mover los paquetes a `features/` y renombrar `queue` | Opus 5.5 | Sonnet 5.5 | Mecánico, con `./mvnw verify` como red |
| El barrido de las citas | Opus 5.5 | Sonnet 5.5, un agente por feature | El mayor volumen de F4, sin decisiones una vez fijado el criterio |

## 3. Las seis rebanadas

F4 no usa el procedimiento de `plan-desarrollo.md` §7 —no hay A1 ni A2, porque no se construye producto—. Lo que sí conserva, y es lo que importa, es el corte: **una rebanada no arranca sin que la anterior tenga sus hallazgos escritos y triados.**

**Cada hallazgo se triaje en uno de tres, siempre, sin una cuarta categoría:**

1. **Bug** — se corrige en F4, con su test de regresión.
2. **Alcance de F5 o F6, anotado a propósito** — con la fase donde vive.
3. **Decisión nueva** — va a su ADR de `docs/adr/`, como sección nueva o reescribiendo la que cambia (agente `escriba-adr`). Un hallazgo que cambia una regla no es un bug: es una decisión que nadie había tomado.

---

### F4.0 — Documentación y conocimiento

**Por qué primero:** las cinco que siguen revisan el código **contra los documentos**. Si el documento está vencido, repite lo que ya dice otro o se contradice con él, cada hallazgo se discute dos veces: ¿está mal el código o está mal el papel?

**Qué se produce:**

- **Se borra lo que ya cumplió su función.** Los documentos de implementación de F1, F2 y F3 (su deuda pasó a §2.1), los pendientes M1–M32 colapsados a un índice, lo histórico de `plan-desarrollo.md` y las secciones de `arquitectura.md` que repiten `CLAUDE.md`. Lo normativo que vivía ahí —la matriz `Admin`/`Owner` de F3— se rescata **antes** de borrar.
- **Arquitectura y modelo de datos pasan a ser skills del repo**, con reglas operativas en `SKILL.md` y el detalle en `references/`. Lo que Claude sabía del proyecto solo por su memoria local —el entorno, los tropiezos de colima y de JDT— pasa a una skill versionada, donde no se pierde ni depende de una máquina.
- **Ningún Javadoc o JSDoc miente.** El caso que abre la lista es el de `OnboardingPage`, que describe una guardia que no existe.
- **Las citas a documentos van por `§` o por `ADR-NN §k`, nunca por número de línea.** Cualquier edición del documento las rompe en silencio, y al abrir F4 había ~15 archivos citando `fase-3-admin-owner.md:110` y similares.

**Terminada cuando:** ninguna cita de código apunta a un documento borrado o a un número de línea, y las skills nuevas cargan sus `references/`.

**Avance.** Hecho: los documentos de F1–F3 borrados con lo normativo rescatado en `roles-y-alcance.md`; M1–M32 colapsados a un índice; §3 de `plan-desarrollo.md` resumida; las skills `arquitectura-backend`, `arquitectura-frontend`, `modelo-datos` y `entorno-local` creadas y las cuatro de procedimiento desduplicadas; ~320 citas del código reescritas a su sección nueva, sin ninguna por número de línea; la memoria local reducida a lo que no es del proyecto; las 8 citas al «contrato de F3.3» —un documento de trabajo que **nunca se versionó**— apuntan ahora a `arquitectura` §2.2 o a su `#n`, y la regla del N+1 que citaban, que no había llegado a ninguna skill, quedó escrita en §2.2 a partir del código y de los ITs que la miden. **Terminada el 2026-10-24.** Lo que faltaba se cerró así: el JSDoc de `OnboardingPage` dice ahora que solo el callback de OAuth manda a `/onboarding` (la guardia que falta sigue como hallazgo de §2.2, para F4.1); el párrafo «currently red» de `AdminUserApiIT` se borró porque `GlobalExceptionHandler.handleUnreadableBody` ya cierra el hueco; las 7 citas a los contratos de F3.1, F3.2 y F3.4 se borraron, y en `ApprovalService` y `RegistrationService`, donde la cita era el único porqué, se escribió el motivo con palabras propias (ADR-01 «Proyecto, proceso y conocimiento» §12 «La documentación del código se explica sola»); y los diagramas ER `11` y `13` suman las tablas de V11 y V12. El barrido de Javadoc/JSDoc se acotó a los dos casos anotados: lo que mienta en otros lados lo encuentran las rebanadas siguientes, y las ~5.400 citas que quedan van al barrido de §2.1.

---

### F4.1 — El mapa de la interfaz

**Por qué primero:** las cuatro que siguen preguntan «¿esto se alcanza?» y «¿desde dónde?». Sin el mapa, cada una lo redescubre por su cuenta.

**Es la rebanada que el cliente pidió por nombre: qué pantallas hay, cómo están conectadas, y qué quedó flotando en el aire.**

**Qué se produce:**

- **El ledger de rutas**: cada ruta del sitemap de `diseno` §2 con cinco columnas — su guard, **desde qué pantalla se llega navegando** (no escribiendo la URL), qué enlaces salen de ella, si está construida, y **qué e2e la visita**. Una ruta que ningún e2e recorre puede romperse sin que nadie se entere.
- **El mapa de navegación**, por contexto: Jugador, Master, Admin y las transversales. Dibujado, no listado: lo que se busca son los nodos sin arista de entrada. **Ya existe**: los diagramas 21–24 de `docs/diagramas/` (ADR-01 §10), un nodo por ruta.
- **Las guardias como objeto de revisión**, no como supuesto: la de sesión, la de onboarding, qué hace `/login` con sesión, y qué pinta un prefijo de contexto sin ruta índice.
- **El inventario de lo que quedó flotando**, en las dos direcciones:
  - **Pantallas sin puerta**: alcanzables solo escribiendo la URL.
  - **Callejones sin salida**: pantallas de las que no sale ningún enlace a otra, sobre todo cuando muestran una entidad que tiene su propia pantalla.
  - **Cruces de contexto**: un enlace de un contexto que aterriza en el prefijo de otro que el lector puede no tener.
  - **Endpoints sin pantalla**: construidos, autorizados, y que ninguna interfaz llama.
  - **Hooks montados en cero lugares.**
  - **Valores de enum que ningún código produce.**
  - **Tipos de notificación que no llevan a ningún lado** — el caso que F1.7 encontró y F2.4 cerró; se vuelve a barrer entero. **Y ahora también los que llevan al lugar equivocado**: tener destino no alcanza, tiene que ser la pantalla o la pestaña que contiene lo que la notificación anuncia.
  - **La coherencia de `config/paths.ts`**: builders sin llamador, constantes que nadie usa, URL escritas a mano que se saltan los builders.
  - **Textos de i18n sin usar**, y su inverso: claves usadas que no existen en `en`. Incluye **cada código de error del backend** (ADR-23 §3): todo código que un endpoint puede devolver tiene su clave en `es` y en `en`, o el lector ve la clave cruda justo cuando algo salió mal.
  - **Valores de estilo sueltos** fuera del `@theme` (regla dura 18).
- **Los cuatro estados obligatorios** de cada pantalla —cargando, vacío, error, sin permiso—, verificados uno por uno, **en tema claro y oscuro y a 375 px de ancho**. Es el punto 5 viejo de §6, hecho de una vez sobre el producto entero.

**El instrumento es un artifact**, como el de F1.7: el ledger es largo y se lee mejor como página que como tabla en markdown. El documento guarda el resumen y los hallazgos; el detalle vive ahí.

**Terminada cuando:** toda ruta del sitemap tiene su fila, todo huérfano tiene su triaje, y ninguna pantalla construida queda sin sus cuatro estados verificados.

**Avance — terminada el 2026-10-24.** Cinco agentes Sonnet 5.5 en paralelo (ADR-01 «Proyecto, proceso y conocimiento» §13): el ledger de rutas, el inventario de lo que quedó flotando y tres recorridos en el navegador real, uno por contexto. Recorrieron cada pantalla en sus cuatro estados, en claro y oscuro, a 375 y 1280 px y en inglés, unas 1.000 capturas. El triaje es de la sesión principal (Opus 5.5), con cada hallazgo grave contrastado contra el código. El ledger completo, las listas y las capturas están en el artifact de F4.1; acá queda el resumen y el triaje.

**El mapa en números.** El router tiene 50 rutas: 35 pantallas y 15 pestañas. Ninguna queda sin puerta en sentido estricto, aunque `/player/profile` y `/player/users/:id` tienen una que no sirve a todos (M30). Hay 9 callejones sin salida y 4 cruces de contexto vivos, y 14 rutas que ningún e2e visita. Los tres prefijos tienen ya su ruta índice. La paridad de claves `es`/`en` está completa, no aparece ninguna clave cruda en ninguna captura, Admin y Owner ven exactamente lo mismo, y los redirects de ADR-20 «Navegación, contextos y ayuda» §2 «Cada contexto es dueño de un prefijo y se cierra a quien no lo tiene» funcionan en los 26 casos probados.

**Lo que esta pasada desmintió de §2.1 y §2.2.**

- Las pestañas Candidatos y Jugadores del master **ya no enlazan** a `/player/users/:id`: desde `f3ab165` abren `PersonSummaryDialog`. Lo siguen diciendo §2.2, §2.3 y los diagramas 22 y 23. El e2e `profile-visibility.spec.ts:128-133` no falla por ADR-20 §2, como suponía §2.4: espera un enlace que ya no existe.
- «Ninguna de las siete pantallas de admin tiene un `Link` hacia afuera» quedó viejo. Hoy enlazan tablas, usuarios, catálogos, la subida de archivos y los detalles de mesa y de usuario. Siguen sin salida la bandeja, los pedidos, la home, los ajustes y las columnas de `/admin/files` (M24).
- El badge `Vetado` se ve bien en los dos temas; el diálogo del historial de roles ya no existe (es una sección de `/admin/users/:id`).

**Triaje.** Una fila por hallazgo, agrupados los que tienen la misma causa o el mismo arreglo. Las categorías son las tres de §3. Cada bug se corrige en F4 con su test de regresión (regla dura 7 «Toda regla de negocio nueva llega con su test»), y cada decisión pasa por `escriba-adr` cuando el usuario la confirme.

| # | Hallazgo | Evidencia | Triaje |
|---|---|---|---|
| M1 «Las horas sin zona» | El backend toma la hora con `LocalDateTime.now()` en la zona de la JVM, que nada fija a UTC. `lib/date.ts` lee esas fechas como UTC, pero `relativeTime.ts:15` y `MasterTableHistoryTab.tsx:40` las parsean con `new Date()` crudo. En la máquina de desarrollo (UTC-6) un archivo recién subido dice «Usado hace 6 horas». En un servidor en UTC se correrían las otras. Es muy probablemente U2 «El seguimiento de la revisión sale en UTC» | `FileService`, `GameTableService`, `BaseEntity` y otras 7 clases con `LocalDateTime.now()`; `lib/date.ts` (`utcInstant`) | **Bug** contra ADR-03 «Modelo de datos y persistencia» §6 «Todo timestamp se guarda en UTC y lo convierte el navegador»: fijar el reloj a UTC en un solo lugar y pasar todo parseo por `lib/date.ts`. Absorbe U2 |
| M2 «La sesión avisada a quien no la puede ver» | `SessionScheduled` y `SessionCanceled` se mandan a candidatos y jugadores, y el destino `/player/my-tables/:id` le responde 403 al candidato en su sección de sesiones. El comentario de `notificationTarget.ts:87-90` afirma lo contrario | `TableSessionService.java:63-64` (`NOTIFIED_STATUSES`), `:253-261` | **Bug** |
| M3 «Las notificaciones de la postulación llevan al lugar equivocado» | `RegistrationRejected` lleva al detalle público, pero el motivo del rechazo solo se muestra en `/player/applications`. `RegistrationAccepted` lleva al detalle público, cuando lo del jugador está en `/player/my-tables/:id` | `notificationTarget.ts:60`; `MyApplicationsPage.tsx:81-88` | **Bug** (§3 de F4.1: «tener destino no alcanza») |
| M4 «El pedido resuelto vuelve a un perfil o a la vista ajena» | `TablePause` resuelto manda al master a `/player/tables/:id`, y si no tiene `Player` lo rebota a `/master`. `PlayerBan` resuelto manda al co-master a `/player/profile`, porque la notificación solo lleva el `registrationId` y no la mesa | `notificationTarget.ts:46`; `ApprovalService.java:582,715` | **Bug** (ya en §2.2, sin triar) |
| M5 «El admin ve botones para un veto que no puede resolver» | En `/admin/requests` la fila `PlayerBan` ofrece Aprobar y Rechazar. El diálogo avisa «no lo resolvés vos» pero deja enviar, y el backend responde 403 | `AdminRequestsPage`; `ApprovalService` (resolutor por tipo) | **Bug** (principio 2 de `diseno` §1; cierra la fila de §2.1) |
| M6 «Contraste insuficiente» | En oscuro, el botón destructivo lleva `text-white` fijo sobre `#e57373`, unos 3:1, e ignora `--color-destructive-foreground`. También la leyenda de `/my/schedule` en claro, sus bloques en oscuro, y el skeleton oscuro | `components/ui/button.tsx:14`; `globals.css:122` | **Bug**. El arreglo va en el envoltorio y no en `components/ui/`, según ADR-21 «Diseño visual e interacción» §13 «Los componentes compartidos se arreglan en su envoltorio» |
| M7 «La página se sale de la pantalla» | Un nombre largo sin espacios desborda el explorador, el detalle, Mis postulaciones (con «Retirar» y «Ver mesa» fuera de la vista), el diálogo de retirar y `/admin/tables` (366 px a 375). Desbordan también los botones deshabilitados con texto largo del detalle, «Create table without a master» en inglés y la barra de `/admin/files/upload`, cortada por la izquierda | informes del recorrido, con capturas | **Bug** contra ADR-21 §7 «Todo funciona en teléfono, y la página no se sale de la pantalla en ningún ancho». El nombre admite 128 caracteres: es alcanzable en producción |
| M8 «Las tablas esconden sus acciones» | La bandeja mide 1.121 px en un contenedor de 992 a 1280 px, y la columna de acciones queda fuera de la vista. Pasa lo mismo con `/admin/requests` y `/admin/files` a 768 px, y con `/admin/tables` cuando hay un nombre largo | `AdminQueuePage`, `DataTable` | **Bug** contra ADR-21 §7 y §11 «Una lista de trabajo actúa con íconos por fila» |
| M9 «Texto cortado sin forma de leerlo» | A 375 px: el título de los ítems de la home del master («F41 …»), «Sesión N» y su fecha, el título de la petición y la etiqueta de sección pisada por «Cómo funciona», «Archivos de la mesa» en 4 líneas, el nombre del co-master, el mensaje de cada notificación, el nombre de cada archivo en `/my/files`, el nombre en el perfil, el input de duración («03:00 a.r») y el título de los diálogos bajo la × | informes del recorrido | **Bug** (ADR-21 §7) |
| M10 «Un 404 parece un error, y un error no deja reintentar» | El detalle de mesa del jugador, el de mi mesa y los cuatro detalles del admin muestran un 404 igual que un 500. El detalle del jugador no ofrece «Reintentar». `MasterTableDetailPage` pinta `ErrorState` sin `onRetry` y `ForbiddenState` sin salida, y sus 7 pestañas lo heredan | `MasterTableDetailPage.tsx`, `TableDetailPage`, detalles de admin | **Bug** contra ADR-21 §8 «Los cuatro estados obligatorios se especifican por arquetipo» |
| M11 «Un error que se lee como "no hay nada"» | El selector de catálogos del asistente dice «No hay nada con ese nombre» cuando la petición falla, y el select de tipos se ve como cargado. En `/admin/users`, una `?page` fuera de rango muestra «Todavía no hay cuentas» y no deja volver. El lienzo de catálogo deja «Traer otro grupo» bajo su error. En `/player/my-tables/:id` de una mesa ajena se pinta la pantalla entera y «Sin archivos» o «Esta mesa no te pide nada» afirman lo que no se pudo leer | informes del recorrido | **Bug** (ADR-21 §8). Lo de `my-tables` ajena se suma a F4.4 «Seguridad», que verifica qué devuelve el backend ahí |
| M12 «La pantalla cambia de forma al cargar» | `/master` y `/my/schedule` pierden el título y la descripción mientras cargan o fallan; las demás pantallas los conservan | informes del recorrido | **Bug** menor (ADR-21 §8) |
| M13 «Lo que tapa el contenido» | La píldora fija «En línea» tapa texto y el botón «Anterior» de la paginación a 375 px. El botón del matraz es el `DevPanel`, solo de desarrollo | informes del recorrido | **Bug** (la píldora); el matraz no es hallazgo |
| M14 «Los códigos de error sin frase propia y el cupo que no se anuncia» | `MAX_PLAYERS_ABOVE_CAP`, `FILE_CATEGORY_NOT_YOURS`, `FILE_CATEGORY_NOT_PUBLISHABLE`, `FILE_CANNOT_SELF_PUBLISH` y `REQUEST_TYPE_NOT_ACCEPTED_HERE` caen al toast genérico. El formulario del cupo no enuncia `tables.max_players_cap`, y `/settings/limits` no lo expone: con cupo 999 solo sale «No pudimos completar la acción». Los siete genéricos (`VALIDATION_ERROR`, `NOT_FOUND`…) usan el toast único a propósito: no es hallazgo | `GameTableService.java:1181`, `FileService.java:258,770,1024`, `ApprovalService.java:214`, `config/query.ts:68` | **Bug** contra ADR-23 «Textos e idiomas» §3 «El backend no escribe ni guarda frases para una persona» y ADR-17 «Configuración del sistema y auditoría» §4 «Los límites que el cliente necesita los publica un endpoint propio». Cierra la fila de §2.1 |
| M15 «Textos que mienten o quedan sin traducir» | El «2 MB» está escrito a mano en tres frases, aunque el límite se edita en `/admin/settings` y el valor viaja. La lista «PDF, Word, PNG y JPG» también va a mano. El botón de cierre de todo diálogo dice «Close» en inglés aun con la interfaz en español. En inglés, el badge dice «Cancelled» y el aviso «Canceled». El aviso `InProgress` repite su título en la descripción. Al país vacío del onboarding lo marca «Ese valor no es válido» en vez de «obligatorio» | `common.json:87-88`, `files.json:146-147`, `help.json:391`; `components/ui/dialog.tsx` | **Bug** (regla dura 18 «Ningún texto ni valor de estilo suelto») |
| M16 «Tipos del frontend que no son el backend» | `WeeklyCommitment.id` no existe en la respuesta. `GameTableHistoryEntry.closedAt` está tipado como siempre presente, y el backend lo marca `@Nullable`. A `GameTableHistoryEntry` le faltan `tableTypeCode` y `tableTypeName`. `AssignMastersRequest.secondaryUserIds` y `listMyCategories` también difieren. `requestBlock` y `approve` están tipados como no leídos, y el `{@link UnreadBody}` no resuelve | `features/tables/types.ts:86-95,276`; `filesApi.ts:62`; `registrationsApi.ts:76` | **Bug** (regla dura 6 «Un espejo a mano por cada `…Response`»). Adelanta parte de F4.2 «La matriz de roles» |
| M17 «El jugador aceptado sigue "postulado"» | En una mesa donde ya es jugador, el detalle dice «Ya tenés una postulación en curso», y el explorador muestra la misma mesa con «Choca con una mesa tuya», o sea, consigo misma | `TableDetailPage`; campo derivado de choque del explorador | **Bug** |
| M18 «La agenda del master sin hora de fin» | La pestaña Agenda muestra «Martes 14:00» y «Duración de una sesión: Sin definir», mientras la tarjeta y el editor dicen 3 horas | `MasterTableScheduleTab` | **Bug** (la duración es por franja desde ADR-08 «Agenda, sesiones y asistencia» §1) |
| M19 «Un "Y" suelto en el buscador» | Con un criterio sin comando queda un «Y» (en inglés «AND») suelto tras el chip | `SearchQueryInput` | **Bug** menor |
| M20 «Un error de `/users/me` se lee como "sin contexto"» | Si `/users/me` falla, `contexts` queda vacío y la persona ve «tu cuenta no tiene ningún contexto». Y esa pantalla no tiene header: ni cerrar sesión, ni idioma, ni tema | `useAvailableContexts.ts:42-51`, `RootRedirect.tsx:36-41` | **Bug**, inferido por lectura: primero se reproduce |
| M21 «Las fichas móviles con etiquetas vacías y la separación del aviso» | En `/admin/users` a 375 px, una etiqueta sin valor queda sola. Las dos filas de acciones del aviso de estado quedan a unos 4 px | informes del recorrido | **Bug** menor |
| M22 «Rutas sin e2e» | 14 de 50: `/admin`, el detalle admin de la mesa con sus 8 pestañas, `/admin/tables/:id/edit`, `/admin/users/:id`, la pestaña Agenda del master y el 404. Justo lo construido para ADR-06 «Roles y alcance» §8 «El admin ve todo» no lo recorre ningún spec | ledger de rutas | **Bug** (falta el test, §4); los escribe F4.2 «La matriz de roles». **Cerrado en F4.2**: recalculadas contra el router eran 11 rutas más el 404 bajo dos prefijos (`/admin/users/:id` y el 404 de raíz ya tenían visita); las cubren `admin-table-detail.spec.ts`, `table-schedule.spec.ts` y `context-gates.spec.ts` |
| M23 «El e2e del perfil espera un enlace que ya no existe» | `profile-visibility.spec.ts:128-133` busca un `link` hacia `/player/users/:id` en el detalle del master, que hoy abre un diálogo | ledger de rutas | **Bug** en el test: se reescribe contra `PersonSummaryDialog` |
| M24 «Pantallas que muestran una entidad y no la enlazan» | En admin, la bandeja no enlaza la mesa ni el solicitante, los pedidos no enlazan la persona ni la mesa, y `/admin/files` no enlaza «subido por» ni «N mesas», aunque `/admin/tables/:id` y `/admin/users/:id` existen. En jugador, `/player/history` no enlaza la mesa terminada | ledger de rutas | **Bug**: el destino existe en el mismo contexto |
| M25 «Lo que el jugador no tiene adónde ir» | `/my/files` nombra las mesas donde se usa cada archivo y no las enlaza. Los perfiles cuentan «mesas terminadas» sin enlazar `/player/history`. Las pestañas Sesiones, Peticiones, Archivos e Historial muestran personas sin «ver ficha». La home de admin no enlaza la bandeja | ledger de rutas | **Decidido el 2026-11-01**: en `/my/files`, cada mesa lleva a tu vista de ella (la del master o `/player/my-tables/:id`), en ADR-14 «Archivos: lectura y bibliotecas» §3. «Mesas terminadas» se abre en el perfil propio (`/player/history`) y en el ajeno (un listado con lo público de cada mesa), en ADR-10 «Perfiles» §7. «Ver ficha» en las cuatro pestañas del master, en ADR-10 §6. La home de admin suma la Bandeja con su contador, en ADR-20 «Navegación, contextos y ayuda» §3 |
| M26 «El onboarding no bloquea y se puede repetir» | Solo `OAuthCallbackPage` manda a `/onboarding`, y cualquier otra entrada lo salta. `PATCH /users/me` (`completeOnboarding`) no comprueba si ya estaba hecho y es el único modo de cambiar nombre y país, así que la pantalla funciona también como edición escribiendo la URL | `UserService.java:178-185`, `UserController.java:85` | **Decidido el 2026-10-24**: nombre y país se piden en el onboarding la primera vez, que bloquea con una guardia de ruta entre por donde entre; quien ya lo completó no vuelve a `/onboarding`, y después los dos se editan en la configuración del perfil. ADR-10 «Perfiles» §4 «Nombre, país y zona horaria se piden la primera vez en un onboarding bloqueante, y después se editan en la configuración del perfil». La zona horaria se sumará a esa configuración si así se decide C13 «País y zona horaria los elige el usuario», que sigue abierta |
| M27 «Las guardias que faltan» | `/login` con sesión muestra el botón de Discord y no redirige. La guardia de sesión no guarda el destino (un enlace profundo se pierde). El 404 se pinta sin header, también bajo un prefijo (`/master/tables/x/y`) | `LoginPage.tsx`, `RootLayout.tsx:28-31`, `router.tsx:140` | **Decidido el 2026-11-01**: las tres. `/login` con sesión redirige a la home, la guardia guarda el destino de un enlace profundo y el 404 se pinta con header. ADR-20 «Navegación, contextos y ayuda» §8 «La sesión decide a dónde se entra» |
| M28 «El filtro por defecto de los pedidos» | `/admin/requests` pone `Pending` en la caja y no en la URL, y lo tipeado se suma al chip (`/status Pending /and …`) | `AdminRequestsPage` | **Decidido el 2026-11-01**: entrar sin `?q=` redirige a `?q=/status Pending`; es un chip normal que se quita, y quitarlo deja `?q=` vacío, que significa «todos». ADR-22 «Buscadores» §6 «El filtro por defecto de una pantalla es un chip más, y viaja en la URL». Cierra la fila de §2.1 |
| M29 «Notificaciones que faltan o sobran» | `ScheduleConflict` le llega también a quien ya es jugador, que en `/player/applications` no tiene nada que hacer. Aprobar una pausa avisa solo al solicitante, no a los co-masters. Ningún aviso llega a los jugadores cuando su mesa se pausa, se cancela o termina. `TableEditedByAdmin` no dice qué cambió | `TableScheduleService.java:245`; `GameTableService.java:778` | **Decidido el 2026-10-24**: quienes están unidos a una mesa —jugadores aceptados y masters— reciben aviso de su pausa (la aprobada también a los co-masters), reanudación, cancelación, finalización y cambios de agenda. ADR-18 «Notificaciones y tiempo real» §3 «Notifica lo que alguien tiene que saber y no tiene otra forma de enterarse», con ADR-06 «Roles y alcance» §8 alineada. **Pendientes del plan de implementación**: que `ScheduleConflict` no le llegue a quien ya es jugador, que `TableEditedByAdmin` diga qué cambió, los tipos de notificación y si se excluye a quien hizo el cambio |
| M30 «Dónde vive el perfil» | Desde M23 queda una sola mitad del motivo de §2.3: el `UserMenu` manda a `/player/profile` a toda cuenta, y a una sin `Player` la rebota. `/player/users/:id` solo se alcanza desde el nombre de un master en el detalle público | `UserMenu.tsx:76`; `TableDetailPage.tsx:129,138` | **Decidido el 2026-11-01**: `/profile` y `/users/:id` viven fuera de los contextos, para cualquier cuenta con sesión, y reemplazan a `/player/profile` y `/player/users/:id`. ADR-20 «Navegación, contextos y ayuda» §7 «El perfil es de la cuenta y vive fuera de los contextos» |
| M31 «Lo construido que nadie usa» | Sin pantalla: `useCatalogValue` y los tres `GET /{systems,tags,platforms}/{id}`, `GET /files/{id}` y `useUploadFile`. También `TaskStatus.Deleted` (no hay borrado de tareas) y las 5 constantes de enum ya anotadas en §2.2. `UserStatus.Deleted` sigue ofrecida como filtro en `/admin/users`, y nunca coincide. Además, 39 de las 43 constantes de `paths.*` sin lector, `notificationsPath()` inexistente (por eso hay una URL a mano), 23 claves `es` sin uso y 19 exports usados solo dentro de su archivo | inventario §1–§3, §5, §6d | **Decidido el 2026-10-24**: se borra todo lo listado. Sin ADR: no cambia ninguna regla, es YAGNI, que ya rige |
| M32 «Valores de estilo sueltos» | `text-[11px]` en `WizardSteps` y `text-[10px]` en `WeeklyScheduleGrid` (ya en §2.3). Además, en `WeeklyScheduleGrid`: `text-white`, `bg-brand-500/85`, la geometría de la grilla y `PX_PER_HOUR = 26`. `max-h-[85svh]` con `grid-rows-[…]` está repetido en `HelpDialog` y `FormDialog` | inventario §7 | **Decidido el 2026-11-01**: `text-2xs` y los colores de la franja salen de `design/build.py` al `@theme`; la geometría de la grilla queda como constante con nombre en el componente. ADR-21 «Diseño visual e interacción» §1 |
| M33 «El diálogo de roles del Owner» | El Owner ve `Admin` y `Owner` como roles que se pueden dar, y lee «Admin y Owner los mueve solo un owner», un texto que no le habla a él | `probe-owner.json` del recorrido | **Decidido el 2026-10-24**: `Owner` no se otorga desde la aplicación —ni la interfaz lo ofrece ni la API lo acepta, y el rechazo va en el backend, no solo escondido—; por ahora se da solo desde la base de datos. El owner sigue otorgando y quitando `Admin`, y la invariante de ADR-06 §2 «La plataforma nunca se queda sin `Owner`, y la invariante toma dos bloqueos» no cambia. ADR-06 «Roles y alcance» §1 «Cuatro roles de plataforma, acumulables y sin jerarquía, salvo `Admin`/`Owner`» |
| M34 «El rechazado vuelve a ver "Postularme"» | Quien fue rechazado en una mesa ve «Postularme» sin ninguna señal del rechazo anterior | `TableDetailPage` | **Decidido el 2026-11-01**: el rechazado ve «Te rechazaron en esta mesa» con el motivo (o el código del rechazo automático) y la fecha, y debajo «Postularme de nuevo». Exige un campo nuevo en el detalle de la mesa. ADR-09 «Postulaciones y veto» §7 |
| M35 «La grilla semanal en el teléfono» | `/my/schedule` y la agenda muestran a 375 px tres días y una tira del cuarto, con el resto desplazable por dentro, y una franja larga recorta su texto | informes del recorrido | **Decidido el 2026-11-01**: debajo de `md`, `WeeklyScheduleGrid` es una lista por día. ADR-21 «Diseño visual e interacción» §7, con ADR-08 «Agenda, sesiones y asistencia» §6 alineada |
| M36 «Los diagramas y el sitemap atrasados» | Los diagramas 22 y 23 dibujan `masterTabs→users`, y el 24 no tiene `userDetail→tableDetail`. `router.tsx` dice «28 routes». El sitemap de `diseno` §2 no tiene fila para `/help` ni para `/master/tables/:id/edit`, y lista `/my/files` bajo Jugador | ledger de rutas | **Bug** de documentación: se corrige al cerrar F4.1 |
| M37 «Las variantes `dark:` de shadcn siguen al sistema operativo» | En Tailwind 4 sin `@custom-variant dark`, las clases `dark:` de `components/ui/` responden a `prefers-color-scheme` y no a `data-theme`: quien elige el tema a mano ve los componentes de shadcn en el otro. Es la causa de fondo de M6; el botón destructivo se corrigió por su cuenta, el resto (`dark:bg-input/30` del outline, entre otros) no | lo encontró el agente que corrigió M6 | **Bug**: declarar la variante `dark` sobre `data-theme` en `globals.css`, y revisar lo que M6 parchó por fuera |
| M38 «El Owner que se da `Admin` pierde su `Owner` sin aviso» | Darle `Admin` a quien tiene `Owner` le quita `Owner` en la misma transacción, por ADR-06 «Roles y alcance» §1. Si un Owner se lo da a sí mismo, pierde su propio `Owner` sin pasar por `CANNOT_REVOKE_OWN_OWNER`, que sí frena la revocación directa. Solo lo detiene `LAST_OWNER` cuando es el último | lo encontró el agente que implementó M33 | **Decidido el 2026-10-27**: un Owner no puede darse `Admin` a sí mismo. Se rechaza con `409 CANNOT_REVOKE_OWN_OWNER`, igual que la revocación directa, y la interfaz no se lo ofrece. Darle `Admin` a otro Owner sigue valiendo. ADR-06 «Roles y alcance» §1 |
| M39 «Las mesas de un archivo después de la tercera» | `/admin/files` enlaza hasta tres de las mesas que usan un archivo y suma «y N más» como texto: de la cuarta en adelante no se llega desde la fila, aunque el backend las manda todas | lo dejó el agente que cerró M24 | **Decidido el 2026-11-01**: «y N más» abre un diálogo con todas las mesas, enlazadas; solo frontend. ADR-14 «Archivos: lectura y bibliotecas» §7 |

**Avance de los bugs — 2026-10-25.** Seis agentes en paralelo (Opus para M1, Sonnet para el resto), cada bug con su test de regresión; la verificación entera está en el commit. Lo que quedó de cada uno:

- **Corregidos**: M1 (la JVM fija UTC en `CentralDungeonApplication`; todo parseo pasa por `lib/date.ts`; cierra también U2 «El seguimiento de la revisión sale en UTC»), M2, M3, M4 (la notificación de un veto lleva ahora `tableId` en sus parámetros, sin migración), M5, M6, M7, M8, M9, M10 y M11 (con `QueryErrorState`, `NotFoundState` y `PageOutOfRangeState`, compartidos), M12, M13, M14 (el cupo viaja en `/settings/limits` y el formulario lo enuncia), M15 (el botón de cierre de los diálogos pasa por el envoltorio `components/DialogContent`), M16, M17 (campo `joined` en las respuestas de mesa), M18, M19, M20 (era real: un error de `/users/me` se leía como «sin contexto»), M21, M23, M36 y la parte bug de M32.
- **A medias — M24**: enlazan el historial del jugador, la mesa de la bandeja, «subido por» en `/admin/files` y el detalle de un pedido (persona o mesa). Falta lo que el backend no manda: el solicitante en la bandeja y en la lista de pedidos, la mesa de un `PlayerBan` y las mesas de un archivo. Exige sumar esos ids a `AdminQueueItemResponse`, `ApprovalRequestSummaryResponse` y `AdminFileResponse`.
- **Pendiente — M22**: los e2e de las rutas sin visita los escribe F4.2 «La matriz de roles». **M37**, nuevo.
- **Efectos que conviene saber**: M2 deja de avisar a los candidatos de los cambios de sesión (no tienen pantalla donde verlas; coincide con M29, que habla de jugadores y masters). M19 hace que el chip «Y» ya no se pueda tocar con la caja vacía para pasarlo a «O»: se escribe `/or`. Con M1, en la base de desarrollo los `DATETIME` que ya estaban calculados en UTC (`table_sessions.scheduled_at`, `due_at`) se ven corridos 6 h hasta recrearla; producción no tiene datos.

**Avance de las decisiones — 2026-10-27.** Cuatro agentes Sonnet en paralelo; el plan de M29 lo armó Opus. La verificación está en el commit.

- **M26, implementada**: una guardia en `RootLayout` manda a `/onboarding` a quien no lo completó, entre por donde entre, y saca de ahí a quien ya lo hizo. Son dos puertas, `POST /users/me/onboarding` y `PATCH /users/me`, como registra ADR-10 «Perfiles» §4. La edición es un diálogo de `/player/profile`. `test-login` completa ahora el onboarding de sus usuarios, porque sin eso la guardia mandaba todos los e2e a `/onboarding`.
- **M29, implementada**: ADR-18 «Notificaciones y tiempo real» §3 registra cómo, incluidos los tipos nuevos, quiénes quedan excluidos y `ScheduleConflict`, que ahora le llega solo a los candidatos.
- **M31, implementada**: se borraron `GET /{systems,tags,platforms}/{id}`, `GET /files/{id}`, `useCatalogValue`, `useUploadFile` y las 6 constantes de enum (`TableApprovedWithChanges` incluida). `paths.*` pasó de 43 a 4 constantes, se borraron 2 builders sin llamador y se sumó `notificationsPath()`. Se borraron 15 claves y no 23: las otras ocho se alcanzan por claves armadas (`t(\`status.${x}\`)`). Además 22 exports quedaron locales y 3 se borraron. Los `POST` de catálogo ya no devuelven un `Location` hacia un `GET` que no existe. `V1__baseline.sql` sigue nombrando `'Pending'` como `DEFAULT` de `task_submissions.status`, pero el código siempre escribe `Submitted` y una migración aplicada no se toca.
- **M33, implementada**: otorgar `Owner` responde `403 OWNER_NOT_GRANTABLE` para todo actor, y el diálogo de roles no lo ofrece. Un Owner solo puede quitarlo. **M38**, nuevo, decidido e implementado el mismo día: un Owner no puede darse `Admin` a sí mismo.
- **Dos de los e2e de §2.4 ya tienen causa** y siguen en rojo, sin relación con estas decisiones. `admin-users.spec.ts:95` hacía clic en un botón «Historial» de la fila de `/admin/users`, que ya no existe: el historial vive en la ficha (ADR-06 «Roles y alcance» §8). **Se corrigió el test y pasa.** Su último paso comprueba ahora que el owner no encuentra en su propia cuenta ni `Owner` ni `Admin`. `profile-visibility.spec.ts:159` falla porque el admin sin `Player` que abre `/player/users/:id` vuelve a `/admin`, y espera M30 «Dónde vive el perfil».

**Avance de los bugs que quedaban — 2026-11-01.**

- **M37, corregido**: `@custom-variant dark` sobre `data-theme`. Sale de `design/build.py`, para que la próxima transcripción no lo pierda, y lo vigila `e2e/theme-variant.spec.ts`, que emula la preferencia del sistema contraria al tema. El parche de M6 en `base.css` se queda: el `dark:bg-destructive/60` de shadcn aclararía el relleno sobre el que `build.py` mide el contraste de 6,75:1. Quedan para una pasada visual en los dos temas los componentes de `components/ui/` que ahora cambian de verdad, entre ellos el `badge` destructivo, con `text-white` sobre `dark:bg-destructive/60`.
- **M24, cerrado**: el backend manda los ids que faltaban. Las respuestas de la bandeja y de los pedidos traen `requestedById`; en la bandeja, el de una mesa es su `Primary`, o quien la creó si no tiene. El resumen de un pedido trae `gameTableId`, y la mesa de un veto se resuelve con una sola query por página. `AdminFileResponse` cambia `uses` por la lista `tables` (`{id, name}`), con la query de usos que ya existía. La bandeja y los pedidos enlazan al solicitante, los pedidos a su mesa y `/admin/files` a las mesas de cada archivo, también en las tarjetas móviles. Lo que no alcanza la fila queda en **M39**, nuevo. `admin-requests.spec.ts:149` sigue en rojo, sin relación con ningún enlace: el diagnóstico de F4.2 mostró que no era un timeout en el flujo de pedir y aprobar el rol `Master`, que pasa, sino el clic en un botón «Historial» que ya no existe.

**Avance de las decisiones del 2026-11-01 — implementadas el 2026-11-02.** Cinco agentes Sonnet en paralelo, agrupados para no compartir archivos. Las cuatro salidas de los bordes que dejaron los escribas las confirmó el usuario.

- **M30**: `/profile` y `/users/:id` cuelgan de `ShellLayout` sin `RequireContext`. Desaparecen `/player/profile` y `/player/users/:id`, y los diagramas 22 y 24 nombran las rutas nuevas. `profile-visibility.spec.ts:159` pasa.
- **M27**: `/login` con sesión va a `/`. El destino se guarda en `sessionStorage` (`lib/postLoginDestination.ts`); es una ruta y no un token. Solo se guarda si la visita empezó sin sesión, se valida como ruta interna al guardarlo y al leerlo, y `RootRedirect` lo consume, así que sobrevive al onboarding. El 404 es un `*` dentro de `ShellLayout` y de cada contexto, con su navegación.
- **M25**: «Mesas terminadas» tiene endpoint propio, `GET /users/{id}/finished-tables`, con la misma puerta que el perfil y el mismo criterio que su contador. El agente le sumó algo: deja fuera las mesas donde quien lee está vetado, para que el perfil de un tercero no filtre el nombre de una mesa que el veto le oculta. Para ese lector, el listado puede tener menos filas que el contador. En `/my/files`, cada uso trae la relación del lector con la mesa (`membership`). «Ver ficha» llega a Sesiones, Peticiones e Historial; **Archivos no nombra a nadie** y queda sin ficha, porque sumar «quién lo adjuntó» sería un campo nuevo, no decidido. La home de admin cuenta la bandeja con su propio listado (`size=1`). Al integrar, en el Historial del master el ícono aparece solo para quien dirige la mesa: la ficha de un admin que no la dirige le responde «no existe» al master.
- **M28**: `AdminRequestsPage` redirige con `replace` a `?q=/status Pending`, y su `updateParams` conserva un `q` vacío. El resto de las pantallas con buscador no cambia.
- **M39**: «y N más» abre un diálogo con todas las mesas.
- **M34**: `GameTableDetailResponse.myRejection` (`justification` o `reasonCode`, más `rejectedAt`), calculado para el actor del token a partir de su última postulación. Al integrar se quitó el «Postularme» de la cabecera cuando hay un rechazo: el camino de vuelta es el botón del aviso, y dos botones con la misma acción sobraban.
- **M32** y **M35**: en el commit propio, `6fdfda8`.
- **E2e, la suite entera contra el backend levantado**: pasan 65 de 68. Los tres en rojo son `admin-requests.spec.ts:149` y `master-dashboard.spec.ts:67`, que ya fallaban antes de F4.1 y pasan a F4.2 «La matriz de roles», y `registration-flow.spec.ts:107`, el nuevo de M34, que se corrigió y pasa: su helper buscaba el botón de la cabecera. El paso nuevo de M28 dentro de `admin-requests.spec.ts:149` se creyó sin validar; F4.2 mostró que el test se cortaba después de él, y lo validó.


---

### F4.2 — La matriz de roles

**Lo que se verifica:** que «quién puede qué» sea lo que los documentos dicen, **probado y no leído de un `@PreAuthorize`**.

- **La matriz completa**: cada endpoint × cada rol. Cuatro roles, más el actor sin sesión, más el actor bloqueado.
- **La matriz `Admin`/`Owner` —la de F3, hoy en la skill `arquitectura`, `references/modelo-datos/roles-y-alcance.md`— termina en una prueba que la recorre.** Una tabla en un documento no impide que alguien escriba `hasRole('ADMIN')` y deje al owner afuera — y eso no se nota en desarrollo, donde el actor de prueba suele ser admin.
- **Pertenencia, que es la otra mitad y la más fácil de olvidar** (ADR-05 §5): el rol correcto sobre el **recurso ajeno**. Un master legítimo pidiendo la mesa de otro master; un jugador pidiendo la postulación de otro; un admin leyendo lo que ADR-06 §8 le permite. Lo que ADR-11 «Comentarios, karma y feedback» §5 le niega —la autoría de los comentarios— no tiene endpoint hasta F5 «Comunidad», y por §4 no se verifica acá.
- **Los tres contextos se cierran pero no son la autorización** (ADR-20 §1, §2): cada layout redirige a quien no tiene el contexto, y el backend no depende de eso. Desde el 2026-11-10 (ADR-20 «Navegación, contextos y ayuda» §1), el `403` por estar fuera de un contexto queda solo donde el permiso es un rol; una lista propia responde `200` filtrada por el actor. La prueba fija las dos mitades.
- **La exclusión `Admin`/`Owner`** de ADR-06 §1 y sus tres invariantes —ahora en la skill `arquitectura`, `references/modelo-datos/roles-y-alcance.md`—, incluida la que dice que la plataforma nunca se queda sin owner.
- **El contrato de las respuestas**: cada tipo de retorno de `features/*/api` contra el `record` que el backend devuelve de verdad. Un tipo del frontend que dice `void` donde llega un cuerpo no rompe nada hoy, y por eso nadie lo nota hasta que una pantalla necesita ese cuerpo.

**Terminada cuando:** existe una suite que recorre la matriz, cada celda que no coincide con la documentación quedó triada, y cada tipo de respuesta del frontend coincide con su `record`.

**Avance — terminada el 2026-11-11.** El plan lo armó Opus 5.5: Fable 5.1, pedido por el usuario por ser seguridad, no estuvo disponible. Lo ejecutaron Opus 5.5 en el diagnóstico, el oráculo, el arnés, el triaje y el sabotaje, y Sonnet 5.5 en las filas, los tests y los e2e, en paralelo y agrupados por archivo. Las decisiones del usuario están registradas en sus ADRs; lo de acá es el resumen.

- **La suite.** `backend/src/test/java/com/centraldungeon/matrix/` recorre los 125 endpoints de producción con seis actores base (sin sesión, bloqueado, `Player`, `Master`, `Admin`, `Owner`), los relacionales de pertenencia (`Primary`, `Secondary`, co-master quitado, candidato, jugador, dueño del recurso) y las combinaciones de roles donde el rol decide algo. Son 1.393 pruebas en cuatro clases. `RoleMatrixCompletenessIT` falla si un mapping real no tiene fila o si una fila no tiene endpoint, exige `@PreAuthorize` en el método de todo handler no público y que no exista un `RoleHierarchy`. `AdminOwnerParityTest` exige que Admin y Owner esperen lo mismo, salvo al mover roles. El esperado lo escribió un agente desde los documentos, sin abrir una anotación. Las reglas quedaron en ADR-24 «Testing» §4.
- **La matriz `Admin`/`Owner` de `roles-y-alcance.md` §3**: sus 12 filas construidas quedan cubiertas por las celdas de Admin y Owner de la suite más la paridad. Las 5 de F6 «Operación» no tienen endpoint todavía; la completitud les exigirá fila cuando existan.
- **El sabotaje.** En una copia aislada se rompió la autorización siete veces: `hasRole('ADMIN')` en un método de admin, crear mesa con `isAuthenticated()`, el `isMasterOf` de editar, el chequeo de cuenta bloqueada del filtro JWT, el filtro de fila viva de `/managed`, un endpoint sin fila (con y sin `@PreAuthorize`) y un `@Nullable` quitado de un record. Cada uno puso en rojo exactamente lo esperado y nada más.
- **El contrato.** `frontend/contract/responseContract.test.ts` compara los 57 records que cruzan HTTP con su espejo y 119 de las 122 llamadas de `features/*/api` con su controller (tres son excepciones explicadas). Corre con `npm run test`.
- **Bugs corregidos, con su celda o test de regresión:**
  - `GET /game-tables/managed` listaba la mesa de la que habían quitado al co-master: faltaba el filtro de fila viva. Lo encontró el diagnóstico del e2e y la matriz lo fijó en rojo antes del arreglo.
  - `GET /files/mine` listaba los archivos `Public` que la persona subió; solo excluía `Library`.
  - Tres espejos del frontend: `AdminFile` heredaba `usages`, `NotificationParams` declaraba opcionales siete campos que siempre llegan, y `TokenResponse` no tenía espejo.
- **Esperados que estaban mal y el código no:** `GET …/sessions` y `GET …/files` de una mesa son lecturas de gestión; quien solo ve la mesa recibe sesiones y archivos en su detalle (ADR-15 «Peticiones de la mesa» §4). `DELETE …/masters/{userId}` responde `200` con la lista: `204` es solo sin cuerpo.
- **Decisiones del usuario, el 2026-11-10:**
  - Las listas propias responden `200` filtrado también fuera de su contexto (ADR-20 «Navegación, contextos y ayuda» §1).
  - Una cuenta bloqueada con token o cookie válidos recibe `401` con el código `ACCOUNT_BLOCKED` en todo endpoint protegido y al renovar la sesión, y el frontend le muestra la pantalla «Tu cuenta está bloqueada» en vez de mandarla a `/login` sin explicación (ADR-05 «Seguridad, sesión y login» §3). El 2026-11-10 se había decidido un `401` sin distinguir el bloqueo; el 2026-11-11 el usuario lo corrigió, después de quedar en `/login` sin saber por qué al probarlo con su propia cuenta. Se implementó con la matriz, un test del refresh, tests de `client.ts` y un e2e. **Ese e2e destapó un bug de seguridad** que la matriz no podía ver, porque cada celda arranca sin sesión: el contexto de seguridad quedaba guardado en la sesión HTTP que existe para el login con Discord, y desde ahí la cookie `JSESSIONID` sola autenticaba cada request, sin token y sin volver a leer estado y roles. Un bloqueo o un rol quitado no tenían efecto hasta que vencía la sesión, y como la protección CSRF está solo en `/auth/refresh`, esa cookie dejaba al resto sin cubrir. Se corrigió con un repositorio de contexto por request y limpiando el contexto ante una cuenta bloqueada; lo fija `SessionDoesNotAuthenticateIT`, escrito antes del arreglo y visto en rojo. F4.4 «Seguridad» verifica que ninguna otra cookie autentique.
  - El vetado deja de ver el perfil del master por esa mesa, y el master sigue viendo al que vetó (ADR-10 «Perfiles» §1, con ADR-09 «Postulaciones y veto» §4): se implementó.
  - Las celdas que ningún documento cubría se fijan como responden hoy. Donde los documentos se contradecían se corrigió el texto: «público» para las mesas es «cualquier sesión» (ADR-06 «Roles y alcance» §5, §6), y reanudar una mesa es solo del admin (ADR-07 «Mesas: ciclo de vida» §2, ADR-18 «Notificaciones y tiempo real» §3).
  - El `409 LAST_OWNER` del doble pedido simultáneo se mantiene (2026-11-04); su test con concurrencia va a F4.3.
- **Lo que queda para F4.4 «Seguridad»:** si una negativa sobre un recurso ajeno es `403` o `404`. La matriz fija hoy lo observado, y F4.4 decide por recurso. También los vetados, borrados y caducados en cada vía de lectura, fuera del alcance de esta matriz a propósito. Que ninguna otra cookie autentique, tras el bug de la sesión HTTP de más abajo. Y un hallazgo del 2026-11-11, triado como **bug**: una ruta inexistente bajo un prefijo público —por ejemplo `/test-discord/…` sin el perfil `test`— responde `500` en vez de `404`, porque el `GlobalExceptionHandler` no convierte el `NoResourceFoundException` de Spring.
- **Los e2e.** `admin-requests.spec.ts:149` y `master-dashboard.spec.ts:67` pasan: eran tests desactualizados, no bugs. El primero buscaba un botón «Historial» que ya no existe, y el paso de M28 «El filtro por defecto de los pedidos» quedó validado con una espera real. El segundo esperaba «No tenés permiso» donde ADR-20 §2 redirige; ahora además pide al backend la gestión de la mesa con el token del co-master quitado. M22 «Rutas sin e2e» se cerró con `admin-table-detail.spec.ts`, el test nuevo de `table-schedule.spec.ts` y `context-gates.spec.ts`, que fija las dos mitades de los contextos para cinco actores.
- ~~**Contradicciones previas que quedan abiertas**, para el `auditor-conocimiento` o F4.5 «La revisión mano a mano»: el diagrama 06 sigue dibujando que levantar el veto lleva a `Rejected` y que el jugador abandona la mesa; ADR-06 §6 dice «`403` sin cuerpo» contra el `ProblemDetail` de ADR-04 §3; ADR-01 «Proyecto, proceso y conocimiento» §8 dice que se cita `ADR-NN §k` desde el código, contra su §12; ADR-07 §1 cuenta once estados y ADR-20 §6, nueve.~~ **Cerradas el 2026-12-10**: el diagrama 06 ya dibujaba el veto vigente, y se corrigieron ADR-01 §8 (no se cita desde el código), ADR-06 §6 (el `ProblemDetail`) y ADR-20 (once estados).
- **Sin verificar:** la pestaña Archivos del detalle admin con archivos cargados (se probó vacía), y las combinaciones de roles en las filas que no las declaran: solo las tienen las filas donde el rol decide algo.

---

### F4.3 — Integridad

**Lo que se verifica:** que los datos no puedan quedar en un estado que ninguna pantalla sepa mostrar.

- **Las invariantes que MySQL no sostiene**, todas juntas y con concurrencia real: un solo `Primary` vivo por mesa (ADR-06 §3), una sola postulación activa por par (ADR-09 §1), el cupo y el rechazo automático (ADR-09 §3), la reserva de la bandeja (ADR-16 §5) y la que F3 estrena, que la plataforma no se quede sin `Owner`. Incluido su borde aceptado, que F4.2 confirmó: con dos owners, dos revocaciones simultáneas sobre la misma persona responden `200` y `409 LAST_OWNER`, y no queda ninguna fila de más en el historial.
- **Las referencias huérfanas que ADR-16 §2 obliga a vigilar.** La referencia polimórfica de `approval_requests` no tiene FK, así que la integridad es del service — y la verificación periódica que la decisión exige se prueba acá.
- **La coherencia del borrado lógico** (ADR-03 §7), que es transversal y por eso no es de nadie: una fila `Deleted` tiene que ser invisible en **todos** los caminos de lectura, no en los que alguien se acordó. Mesas (ADR-07 §6), postulaciones, vínculos de catálogo (ADR-04 §7), archivos, filas de `masters` (ADR-07 §8).
- **La cadena de claves foráneas que rompió la limpieza del e2e cinco veces** —F1.2 la agenda, F1.3 el calendario, F1.4 los archivos de mesa, F1.5 las entregas y F2.2 los archivos de la postulación, todas en `TestDataService` (ADR-07 §9, ADR-24 §3)—. **Cinco veces es una clase de error que merece una barrera, no una corrección más**, y el motivo es cómo se manifiesta: la limpieza responde `500`, nadie lo mira porque las pruebas ya terminaron, la base se llena, y **la corrida siguiente falla por paginación en un lugar que no tiene nada que ver** — en F2.2 fueron 16 pruebas en rojo y un admin buscando una fila que había quedado fuera de la primera página. Acá se verifica que el orden de borrado cubra el grafo entero, y **se decide la barrera**: el candidato obvio es que la limpieza falle ruidosamente en vez de en silencio, o un test que recorra el grafo de `@Entity` y exija que toda tabla puente esté en la lista.
- **Lo derivado contra lo guardado** (ADR-03 §1, ADR-14 §3): los conteos de jugadores, la asistencia agregada (ADR-08 §5) y los usos de un archivo se derivan y no se cachean. Se comprueba que ninguna ruta haya introducido una copia.

**Terminada cuando:** cada invariante tiene su test de integración con Testcontainers, y el barrido de borrado lógico cubrió cada entidad con `deleted_at`.

**Avance — terminada el 2026-11-14.** Planeó y ejecutó Opus 5.5, como pide §2.6. La sesión armó el plan con tres exploraciones; los bloques de postulaciones, owners y ajustes, borrado lógico y limpieza corrieron en paralelo como agentes Opus, y el frontend lo hizo Sonnet 5.5. Revisaron `revisor-backend` y `revisor-seguridad`. **No fue una rebanada solo de tests: encontró bugs reales.** Cada uno se vio en rojo con su test antes de corregirse.

- **El método de los IT de concurrencia.** Una carrera entre transacciones se hace determinista con `LockGate` (`backend/src/test/java/com/centraldungeon/common/LockGate.java`):
  - una transacción de test retiene el lock que el service va a pedir;
  - espera a que los contendientes estén encolados detrás;
  - recién entonces lo suelta.

  Así cada contendiente ya hizo su lectura previa, que es justo la que hay que probar. Se cuenta lo que queda en la base, no solo las respuestas. Dos tropiezos quedaron resueltos en el helper:
  - el usuario `test` del contenedor no puede leer las vistas de locks (`LockGate.monitor` se conecta como `root`);
  - `innodb_trx` no lista una transacción cuya primera escritura es la que espera, así que se cuenta en `performance_schema.data_lock_waits`.

  La regla quedó en la skill `arquitectura` §5.1.
- **Bugs de concurrencia** (REPEATABLE READ: la primera lectura de la transacción congela la foto, y quien la hizo antes de esperar el lock despierta con datos viejos):
  - **El cupo no se controlaba**: postularse y aceptar no miraban `max_players`, y una mesa llena aceptaba a una persona más. Ahora los dos responden `409 TABLE_FULL`, como ya pedía ADR-09 «Postulaciones y veto» §7.
  - **Dos aceptaciones por el último lugar** daban `200` + `200`. **Dos vetos simultáneos** dejaban dos filas en el historial. Aceptar contra rechazar, y retirarse contra el rechazo automático, terminaban en deadlock, que en HTTP era un `500`. En `accept`, `reject`, `withdraw`, `block` y `unblock`, el lock de la mesa va ahora primero, y los tres primeros corren en `READ COMMITTED`, porque encontrar la mesa a partir de la postulación es una lectura previa.
  - Aprobar o rechazar un pedido de veto toma el lock de la mesa antes que el del pedido, el mismo orden que el veto directo; el orden inverso daba deadlock.
  - **Con tres o más owners**, dos revocaciones simultáneas de la misma persona dejaban dos filas `Revoked`. Ahora la segunda es idempotente. Con dos owners sigue siendo `200` + `409 LAST_OWNER`, como se confirmó el 2026-11-04.
  - **El job que libera reservas vencidas** devolvía a `Pending` un pedido, o a `Preparation` una mesa, que un admin acababa de resolver: leía sin lock y escribía la fila vieja. Ahora lee con lock.
  - **Dos ediciones del mismo ajuste** dejaban un historial que se salteaba un paso. Ahora se serializan (ADR-17 «Configuración y auditoría» §3). La carrera de la primera edición de una clave termina en un deadlock que MySQL rompe, y responde `409 CONFLICT` en vez de `500`.
- **Bugs de borrado lógico y visibilidad:**
  - **El archivo compartido de una mesa nunca pública** lo descargaba cualquiera que tuviera su id. La cuarta vía de `FileService.requireReadable` solo preguntaba por el veto; ahora hace la misma pregunta que el detalle de la mesa (`TableVisibilityService.canSee`).
  - **Borrar una mesa no arrastraba** sus archivos, las plantillas de sus peticiones ni sus vínculos de catálogo, así que aparecía en los usos de un archivo, inflaba el conteo de usos y dejaba el archivo fuera de la purga. Ahora el borrado los marca con la misma fecha (ADR-07 «Mesas: ciclo de vida» §6).
  - Una mesa borrada respondía `409 «status Deleted»` a una transición y `200` a un admin en su historial. Ahora es `404`.
  - En el historial de estados, la primera corrección dejó un hueco que encontró `revisor-seguridad`: el vetado recibía `403`, y eso confirmaba que la mesa existe. Ahora quien no supervisa la mesa recibe el mismo `404` que su detalle.
  - **El co-master quitado no volvía a encontrar la mesa** en el explorador. El filtro miraba también las filas quitadas, y su Javadoc decía lo contrario de lo que hacía.
  - **Un valor de catálogo dado de baja o sin aceptar** se mostraba a cualquiera, contra ADR-12 «Catálogos» §5. Ahora solo lo ven quien dirige la mesa y el admin, con su estado, y el formulario lo marca «Dado de baja» (decisión del usuario).
  - Los pedidos de veto de una postulación retirada seguían listados.
- **La limpieza del e2e** (`TestDataService`):
  - Su barrera es `TestDataCleanupIT` (ADR-24 «Testing» §3). Uno de sus tests calcula desde `information_schema` las tablas que cuelgan de `users` o de `game_tables` y falla si alguna no está declarada como limpiada o exenta. El otro puebla las 28 tablas limpiadas y corre la limpieza.
  - **Encontró un sexto orden roto**: `table_sessions` se borraba antes que `table_tasks`.
  - Se sumaron dos FKs que faltaban.
  - Un `500` ahora deja su traza en el log. Lo que el framework ya sabe describir, como una ruta inexistente, va a DEBUG, para que nadie pueda llenar el log sin sesión.
- **Lo que encontró la revisión, ya corregido y con su test en rojo antes del arreglo:**
  - **Resolver un `PlayerBan` desde `/admin/requests` tomaba los locks al revés** (pedido antes que mesa). Contra un veto directo daba deadlock, o pisaba con `Approved` un rechazo ya confirmado. Ahora toma la mesa primero, en `READ COMMITTED`, y el veto directo cierra los pedidos abiertos leyéndolos con lock.
  - **Dos revocaciones u otorgamientos simultáneos de `Master` o `Player`** dejaban dos filas en el historial. Ahora la asignación del target se lee con lock.
  - **Guardar una mesa con un valor de catálogo dado de baja respondía `409`**, contra la decisión de este mismo día. El estado vinculable se exige ahora solo a los ids nuevos.
  - Un IT abría la compuerta contando sentencias en curso, no esperas de lock, y podía pasar por azar. Ahora todos usan `LockGate`.
  - Una falla de lock responde `409` y queda en el log en `WARN`.
- **Decisión del usuario, el 2026-11-14** (ADR-09 «Postulaciones y veto» §5): primero se eligió que levantar un veto con la mesa llena devolviera como `Candidate` a quien era `Player`, y se corrigió el mismo día: con la mesa llena la persona queda `Rejected` con `TABLE_FULL`, sea que antes fuera `Player` o `Candidate` (ver «El veto lo decide un admin…», más abajo). El veto se levanta siempre y la mesa nunca queda por encima de `max_players`.
- **El arranque real**: `ProductionWiringIT` levanta el perfil `prod` y verifica los tres jobs con su cron, el tope de `multipart` y el guard de `SettingsService`.
- **Topes**: las listas de ids de catálogo al escribir una mesa admiten 64 como máximo, con espejo en el zod del formulario.
- **Lo que estaba bien:**
  - Lo derivado se deriva: conteos de jugadores, asistencia y usos, sin copias. Las únicas cachés son `userAuth` y `systemSettings`.
  - `registration_files` no lleva a ninguna respuesta una postulación borrada.
  - Un solo `Primary` por mesa también se sostiene por la ruta HTTP: el IT con la compuerta pasó verde sin arreglo.
- **Verificación**:
  - `./mvnw verify` en verde, con todas las correcciones de la revisión: 735 unitarios y 1.645 IT.
  - Vitest con 904 tests y `npx tsc -b`, en verde.
  - Los 27 e2e de postulaciones, veto y pausa, archivos de mesa y de postulación, ciclo de vida, búsqueda, ajustes, pedidos y catálogos. Una primera corrida dio 16 en rojo porque el backend se reinició a mitad de camino por una compilación (`entorno-local` §2); repetida sin compilar, pasó entera.
  - Al terminar, Surefire avisa que tuvo que matar su JVM porque el hilo `scheduling-1` de los contextos cacheados sigue vivo. No es una falla: la build da `SUCCESS`, y no se verificó si ya pasaba antes de esta rebanada.
- **Decisiones del usuario, el 2026-11-11**, registradas en ADR-07 §6, ADR-12 §5, ADR-17 §3 y ADR-24 §3 (la regla del lock primero, en ADR-06 «Roles y alcance» §2; el cupo, en ADR-09 §3):
  - la barrera de completitud;
  - quién ve un valor de catálogo no aceptado;
  - serializar los ajustes;
  - que el borrado de una mesa arrastre lo suyo.
- **Para F4.4 «Seguridad»:**
  - `/managed` y las transiciones sobre una mesa nunca pública distinguen «existe» de «no existe» con `403` frente a `404`.
  - `canOversee` no mira si la mesa está borrada; hoy no es explotable, porque el borrado ahora desvincula los archivos.
  - Las excepciones del framework siguen respondiendo `500` (`NoResourceFoundException`, método o media type no soportados, parámetro faltante).
  - Otorgar `Admin` dos veces a la vez a quien no es owner puede dejar dos filas `Granted`, sin test. No se tocó, porque leer antes con lock las filas del target abre un deadlock con la revocación de `Owner`.
  - Dos primeros otorgamientos simultáneos de un rol que la persona nunca tuvo chocan en los gap locks: uno pasa y el otro recibe `409 CONFLICT`. No se probó.
  - Aprobar o rechazar un pedido de veto sobre una mesa borrada responde `404` en vez de `409 REQUEST_ENTITY_GONE`, coherente con que una mesa borrada no existe para ninguna lectura. El caso natural de ese código, la postulación retirada, se conserva.
- **Sin verificar:**
  - el paso de catálogos del asistente con más de 64 valores;
  - las mesas ya borradas de la base de desarrollo, que conservan vínculos vivos, sin migración de datos porque el proyecto no es productivo.

---

### El veto lo decide un admin y una mesa en curso busca jugadores

**Una excepción a F4 «Revisión», que no construye**: el usuario corrigió el 2026-11-14 cómo funciona el veto, y se construyó entre F4.3 «Integridad» y F4.4 «Seguridad». Lo planeó Fable 5.1. Las reglas quedaron en ADR-09 «Postulaciones y veto» §2, §3, §5 y §6, ADR-16 «Pedidos con aprobación y bandeja de admins» §1 y §2, ADR-07 «Mesas: ciclo de vida» §11 «Una mesa en curso puede buscar jugadores, y no es un estado», ADR-06 «Roles y alcance» §8, ADR-03 «Modelo de datos y persistencia» §7, ADR-20 «Navegación, contextos y ayuda» §9 y ADR-21 «Diseño visual e interacción» §10.

- **Decisiones del usuario, el 2026-11-14:**
  - cualquier master vivo pide el veto con justificación, y lo decide un admin desde la bandeja, desde `/admin/requests` o desde la pestaña Jugadores de `/admin/tables/:id`. Nadie veta directo, y mientras el pedido espera la persona sigue en la mesa;
  - el veto lo levantan el `Primary` o un admin, con motivo. Si la mesa se llenó entretanto, la persona queda `Rejected` con `TABLE_FULL` y puede volver a postularse;
  - una mesa `InProgress` con lugar libre puede buscar jugadores (`seeking_players`, migración V15). Mientras busca, aparece en el explorador y acepta postulaciones; se apaga sola al llenarse y al salir de `InProgress`;
  - un pedido de veto cuya postulación se retiró se puede rechazar; aprobarlo sigue siendo `409 REQUEST_ENTITY_GONE`;
  - no hay notificaciones nuevas.
- **Decisiones del usuario, el 2026-11-15:**
  - nadie aprueba su propio pedido de veto (`409 OWN_REQUEST_NOT_APPROVABLE`); rechazarlo sí;
  - el sujeto de un pedido (persona y mesa) se sigue viendo aunque la postulación se haya retirado, como excepción al borrado lógico invisible;
  - bajar el cupo hasta igualar a los jugadores llena la mesa igual que aceptar al último: rechaza a los candidatos con `TABLE_FULL` y apaga la búsqueda.
- **Decisiones del usuario, el 2026-11-16:**
  - el aviso de estado admite una segunda frase propia, el prop `hint` de `StatusNotice`. Se descartaron concatenar las dos frases y escribir una clave por combinación;
  - un admin que co-dirige una mesa, en `/master`, actúa como master. Para levantar o resolver como admin entra por `/admin`;
  - la fila del vetado muestra las dos razones: quién pidió el veto y su justificación, y debajo quién lo aprobó y su nota.
- **Decisión del usuario, el 2026-11-17** (ADR-09 «Postulaciones y veto» §5 «El veto lo pide un master y lo decide un admin; lo levanta el `Primary` o un admin, con registro»): el veto se aplica solo a un `Player`, nunca a un `Candidate`; al candidato que no se quiere se lo rechaza con motivo. Hasta ese día el backend aceptaba pedir el veto de un candidato, aunque la pantalla solo lo ofrecía en la pestaña Jugadores. Pedirlo y aprobarlo sobre un candidato responden `409`, y levantar un veto devuelve a `Player`, o a `Rejected` con `TABLE_FULL` si la mesa se llenó entretanto. Los vetos viejos de candidatos que pudiera haber en una base local se siguen levantando a su `from_status`, sin migración porque el proyecto no es productivo.
- **Lo que encontraron los revisores, ya corregido:**
  - `revisor-backend` y `revisor-seguridad`:
    - bajar el cupo no llenaba la mesa;
    - un admin podía aprobar su propio pedido;
    - la lista de pedidos de veto de una mesa perdía los de una postulación retirada;
    - levantar el veto miraba la postulación antes que la pertenencia;
    - había Javadocs que mentían.
  - `revisor-frontend`:
    - «Buscar jugadores» no pedía confirmación, y su test pasaba en vacío;
    - aceptar, vetar o aprobar dejaba vieja la caché del detalle de gestión, así que con la mesa llena el aviso seguía ofreciendo «Dejar de buscar»;
    - el enlace a los jugadores salía también en los pedidos de pausa;
    - la ayuda remitía a una «pestaña Estado» que no existe, en esta función y en otras siete;
    - «Sobre: X» estaba escrito a mano en tres pantallas y ahora es el componente `SubjectLine`;
    - el chip «Busca jugadores» no tenía la forma de sus vecinos.
  - `auditor-conocimiento`:
    - el Javadoc de `TableRegistrationStatus` seguía diciendo que vetaba el `Primary`, y citaba ADRs y fases;
    - dos textos de ayuda del veto describían el botón viejo;
    - había repeticiones menores entre ADR-16 y ADR-09.
- **Para F4.4 «Seguridad»**: el vetado o un extraño reciben `403` en lugar de `404` en las escrituras de master sobre una mesa (`setSeekingPlayers`, `submitPlayerBan`, `unblock`, `start`, `markPauseRequested`…), y eso confirma que la mesa existe. Se decide para todas a la vez.
- **Deuda**:
  - `/admin/requests` y `/requests/mine` hacen una consulta por fila al leer `requestedBy` y `claimedBy` en `ApprovalMapper.toSummaryResponse`; es anterior a este cambio;
  - el orden de las comprobaciones de `submitPlayerBan`, `unblock` y `setSeekingPlayers` está escrito dos veces, en ADR-09 §5 y ADR-07 §11 y en `arquitectura` `reglas-negocio.md`.
- **Verificación**:
  - `./mvnw verify`: 764 unitarios y 1.640 IT;
  - Vitest: 935 tests, y `npx tsc -b` limpio;
  - los 11 e2e de `table-veto-and-pause`, `table-seeking-players`, `registration-flow`, `admin-requests` y `admin-table-detail`, con `--workers=1`;
  - el `grep` de los nombres borrados (`blockDirectly`, `approveBanRequest`, `NOT_FOR_ADMINS`, `useBlockPlayer`, `useResolveBanRequest`…) queda vacío.

---

### F4.4 — Seguridad

**Lo que se verifica:** que lo que no se puede ver, no se vea — y que negar no confirme.

- **IDOR por recurso**, sistemáticamente: para cada entidad con id en la URL, el actor equivocado recibe la respuesta correcta. **Y la respuesta correcta a veces es `404` y no `403`**, que es una regla de este proyecto y no una preferencia: el veto (ADR-09 §4), la mesa borrada (ADR-07 §6) y el perfil caducado (ADR-10 §3) lo niegan sin confirmar que existan.
- **Las vías de lectura de un archivo**, que para F4 son siete y llegaron de a una: propio, publicado, adjunto privado de una mesa que dirigís, compartido por una mesa (ADR-14 §2), entregado a una petición (ADR-14 §2), adjunto de un pedido (ADR-15 §3) y adjunto de una postulación (F2.2). **Cada una se prueba con el actor que no debería pasar**, y con el vetado que F3.4 agregó a todas. El número no se da por bueno: se cuenta contra el Javadoc de `FileService.requireReadable`, que es donde viven de verdad.
- **La lista blanca del sanitizador** (ADR-03 §8, ADR-05 §6) sobre los tres campos de texto enriquecido, al guardar y al servir. Es la superficie de XSS más directa del sistema.
- **El circuito de sesión** (ADR-05 §2): el access token en memoria y nunca en `localStorage`, el refresh rotativo en cookie `httpOnly`, el CSRF activo solo en `/auth/refresh`, el reintento único ante `401`, y que el token de Discord se descarte al terminar el callback.
- **Que el JWT no autorice** (ADR-05 §3): los roles se releen de la base en cada request, y un rol quitado deja de valer dentro de la ventana de la caché de ADR-05 §3 — que el bloqueo de F3.1 tiene que invalidar en el momento.
- **Que ningún `Map<String, Object>` cruce HTTP** (regla dura 3) y que ningún endpoint devuelva más de lo que la pantalla necesita.
- **El doble de login de pruebas** (`TestLoginController`, ADR-24 §1, §2) **no existe fuera del perfil `test`**. Es la verificación más barata de esta rebanada y la más cara de olvidar. Lo mismo para sus hermanos `TestDataController` y el Discord falso de `TestDiscordController`.
- **Las dependencias.** Al abrir F4, GitHub reporta 117 alertas de Dependabot (6 críticas). Se separan las de `legacy/` —que se borra al alcanzar paridad y no se despliega— de las de `backend/` y `frontend/`, y cada una de estas se triaje como las demás: se sube la versión (una major es decisión, regla dura 15), se justifica que no aplica, o se anota.
- **El rate limiting, que no existe ni tiene decisión.** Ningún documento ni decisión lo menciona, y hay superficies que lo piden: el login con Discord, las escrituras que cualquier `Player` puede repetir (postulaciones, y en F5 los comentarios anónimos) y la subida de archivos. Su triaje es **decisión nueva** (categoría 3): qué endpoints, con qué límite y dónde vive el contador. No se agrega código antes de esa decisión.

**Fuera de alcance, con su motivo:** el anonimato de los comentarios (ADR-11 §5, ADR-06 §8) no se puede verificar porque los comentarios son **F5**. Queda anotado como la primera línea de la revisión de esa fase.

**Terminada cuando:** cada vía de lectura tiene su prueba negativa, y ninguna negativa devuelve un código que confirme lo que niega.

#### Avance — terminada el 2026-11-22

Planeó Fable 5.1; ejecutó Opus 5.5 con agentes Opus y Sonnet por tarea; revisaron `revisor-seguridad` y `revisor-backend`. El plan con sus tareas está en `~/.claude/plans/f4-4-seguridad.md`. El texto de arriba («el refresh rotativo», «el CSRF activo solo en `/auth/refresh`», «siete vías») es el plan de la rebanada: lo que rige ahora está en las ADRs que se nombran abajo.

- **Decisiones del usuario, el 2026-11-18:**
  - **«Negar no confirma»** (ADR-05 «Seguridad, sesión y login» §10): lo que el actor no puede ver es `404`, con el mismo cuerpo que un id inexistente; `403` solo si lo ve y no puede hacer la acción; después, el estado (`409`).
  - **Rate limiting** (ADR-05 §11): un filtro propio sobre Caffeine, contado por instancia, con `429 RATE_LIMITED` y `Retry-After`.
  - **Refresh revocable** (ADR-05 §2): tabla `refresh_tokens` (V16) con familias; rotar revoca el anterior, reusar uno rotado revoca la familia, logout revoca la familia.
  - **Logout con CSRF**, **swagger apagado en `prod`** (ADR-05 §12) y **`listMyCategories` con un record**.
  - **Archivos** (ADR-14 «Archivos: lectura y bibliotecas» §2, ADR-15 «Peticiones de la mesa» §3): el formulario de una petición a «Candidatos» lo abre quien ve la mesa; toda la biblioteca la abre cualquier admin; el de una petición cerrada se sigue abriendo como histórico.
  - **El buscador de co-masters se acota** (ADR-07 «Mesas: ciclo de vida» §8): mínimo de 2 caracteres, tope de 20, siempre la primera página.
  - Las dos carreras de roles de F4.3 se tratan como bugs de integridad (ADR-06 «Roles y alcance» §2).
- **Decisiones del usuario, el 2026-11-20:** el refresh se serializa entre pestañas con `navigator.locks`, y un job diario purga `refresh_tokens`.
- **Decisiones del usuario, el 2026-11-22**, tomadas sobre lo que encontraron la verificación y las revisiones:
  - **Ventana de gracia de 30 s en el refresh** (ADR-05 §2): corrige el descarte anterior, porque recargar la página dos veces seguidas cerraba la sesión.
  - **El logout que falla reintenta y avisa.**
  - **Rate limiting ampliado** (ADR-05 §11): IPv6 por /64; propuestas de catálogo, 20 por hora; buscador de co-masters, 30 por minuto, con el orden fijado por el servidor.
  - **El choque de agenda al sumar un co-master nombra la otra mesa solo si el actor la ve** (ADR-08 «Agenda, sesiones y asistencia» §2).
  - **`prod` y `test` no arrancan juntos** (ADR-24 «Testing» §1).
- **Bugs encontrados y corregidos, cada uno con su test:**
  - **Archivos:** el formulario de una petición se abría a cualquier candidato o jugador de la mesa, incluido el material personal dirigido a otro jugador.
  - **JWT:** un token de una persona que ya no existe respondía `404` en vez de `401`.
  - **Framework:** sus excepciones (ruta inexistente, método no soportado) respondían `500`.
  - **Sesión:**
    - el token de Discord quedaba en un `InMemoryOAuth2AuthorizedClientService` y la sesión del intercambio OAuth seguía viva;
    - logout no pedía CSRF;
    - el refresh no se podía revocar: una cookie robada valía 30 días;
    - con la familia revocable, recargar rápido cerraba la sesión (visto 3 de 3 en `table-search.spec.ts`).
  - **Visibilidad:**
    - unos 40 sitios respondían `403` sobre recursos que el actor no ve; 313 celdas de la matriz en rojo antes del arreglo, y el sabotaje de un `requireVisible` puso en rojo exactamente sus 31 celdas;
    - cinco lecturas de gestión respondían `200 []` sobre una mesa borrada o inexistente;
    - `submissions/mine` respondía `200` a cualquiera;
    - dos `404` tenían un cuerpo distinto del de un id inexistente;
    - el `409` del choque de agenda nombraba borradores ajenos.
  - **Roles:**
    - dos otorgamientos de `Admin` simultáneos dejaban dos filas `Granted`;
    - otorgar `Admin` a un owner mientras otro le revocaba `Owner` dejaba dos filas `Revoked`.
  - **Rate limiting:** el log del `429` guardaba un hash reversible de la IP, y una ventana de `0s` en la config habría dado `500` en cada login.
  - **Editor:** aceptaba enlaces `mailto:`/`tel:` y encabezados h4–h6 que el servidor descarta al guardar.
  - **Frontend:** un `429` en el refresh cerraba la sesión.
- **Lo que estaba bien, ahora con test:**
  - ninguna cookie autentica sola;
  - el access token vive solo en memoria;
  - el destino post-login no es un open redirect;
  - el sanitizador limpia al servir (39 casos con HTML hostil insertado por SQL directo);
  - la descarga va como `attachment` con `nosniff`;
  - los dobles de prueba responden `404` en `prod` y en `dev`;
  - no queda ningún tipo abierto en HTTP.
- **Dependencias:** de las 146 alertas abiertas, 124 son de `legacy/`; las 22 del frontend se resolvieron subiendo `vite`, `zod`, `vitest` y tres transitivas dentro de su major. Queda `picomatch` ≤ 4.0.7, sin versión corregida, que solo compara globs de la configuración de build y no viaja al navegador.
- **Para F6 «Operación»:**
  - `forward-headers-strategy: native` confía en el `X-Forwarded-For` de toda la red privada, no solo del proxy propio; se fija `server.tomcat.remoteip.internal-proxies` cuando se decida la topología (ADR-02 §5);
  - los refresh emitidos antes de V16 dan `401`: cada persona vuelve a entrar una vez al desplegar.
- **Para F4.5 «La revisión mano a mano»:**
  - el barrido de las citas viejas de ADRs y fases en el código — **Hecho** el 2026-11-24, junto con el español que quedaba en comentarios y en nombres de test;
  - el término «cajón» en comentarios y en `requireOwnCajon` de `FileService` — **Hecho** el 2026-11-24: en el código es «category», como el tipo `FileCategory`;
  - un `429` en el login se ve como JSON crudo, porque es una navegación — **Hecho** el 2026-11-23: la puerta del login redirige a `/auth/callback?error=RATE_LIMITED&retryAfterSeconds=N`;
  - una subida múltiple rechazada por el límite solo lista el archivo como fallido, sin el motivo — **Hecho** el 2026-11-23: cada archivo fallido lleva el motivo traducido de su código de error.
- **Sin verificar:**
  - el `native` de Tomcat detrás de un proxy real;
  - el servidor de Vite de desarrollo sigue con la versión anterior en memoria: no se pudo reiniciar desde la sesión.
- **Verificación:**
  - `./mvnw verify`: 843 unitarios y 2329 IT. La corrida final dejó un solo rojo, `TableSessionIT`: buscaba el nombre de la mesa en el mensaje de la excepción, donde ya no va. Se corrigió la aserción y volvió a correr en verde, 7 de 7.
  - Vitest: 957 tests en verde; `npx tsc -b` limpio y Prettier sin cambios pendientes.
  - Los 104 e2e de la suite entera en verde, con `--workers=1`. En una primera corrida quedaron 2 en rojo, que dieron dos correcciones:
    - un selector ambiguo de `context-gates`;
    - el cierre de sesión al recargar, que dio la ventana de gracia.

---

### F4.5 — La revisión mano a mano

**Es la rebanada del cliente, no de un agente.** Las cuatro anteriores producen el instrumento; esta es la pasada humana sobre el producto real.

**Cómo se ejecuta:**

- Se recorre el producto **navegando**, con el mapa de F4.1 al lado, con un actor por rol armado desde el `DevPanel` (ADR-19 §9).
- **Cada hallazgo se anota en el momento**, con la pantalla, lo que se esperaba y lo que pasó. Un hallazgo que se recuerda al final se recuerda mal.
- **Cada hallazgo se triaje en los tres de §3**, uno por uno, sin dejar ninguno «para ver después».
- Lo que se corrige, se corrige **con su test de regresión**: si un humano lo encontró una vez, un test tiene que encontrarlo la próxima.

**Terminada cuando:** el registro de hallazgos está cerrado — cada uno corregido con su commit, o anotado con su fase y su motivo.

## 4. Lo que F4 explícitamente NO hace

| Queda fuera | Por qué |
|---|---|
| Construir pantallas o endpoints nuevos | F4 verifica. Una pantalla que falta es un hallazgo, y su fase es F5 o F6 |
| Escribir los tests unitarios que las fases debían escribir | Si falta uno, es un hallazgo y su triaje es «bug»: la fase no cumplió el punto 2 de §6 |
| Rediseñar | Un cambio de diseño es una decisión (ADR-01 §3, categoría 3), y se toma con su número antes de tocar nada |
| Verificar comentarios, karma y feedback | Son **F5** y todavía no existen |
| Verificar auditoría, tiempo real y «ver como» | Son **F6** |
| Optimizar rendimiento | No está en el alcance de ninguna fase todavía, y meterlo acá lo convertiría en trabajo sin destino |

## 5. Cómo se mide que sirvió

Una fase de revisión que termina sin hallazgos no probó que el producto esté bien: probó que la revisión fue floja. Las tres señales de que F4 hizo su trabajo:

1. **El inventario de huérfanos está vacío o justificado**, ítem por ítem. Cero ítems sin triaje.
2. **La matriz de roles existe como suite y corre en verde**, y cada celda que no coincidía con los documentos terminó en una corrección o en una decisión.
3. **Todo hallazgo corregido tiene su test de regresión.** Es la diferencia entre haber revisado y haber arreglado: sin el test, el mismo bug vuelve en F5.
4. **La documentación que queda describe el código de hoy.** Ninguna cita rota, ningún bloque de Javadoc o JSDoc que afirme algo que el cuerpo no hace, y ninguna regla escrita en dos lugares.

## 6. Verificación

Se prueba **contra el backend y el frontend que ya están corriendo** — no se levantan instancias paralelas.

```bash
cd backend && ./mvnw test          # unitarios, sin Docker
cd backend && ./mvnw verify        # + Testcontainers (colima arriba)
cd frontend && npx tsc -b          # typecheck strict
cd frontend && npm run test        # Vitest
cd frontend && npm run test:e2e    # Playwright contra el backend real
cd frontend && npm run format      # prettier del repo (ADR-02 §4)
```

**Nunca `./mvnw clean` con el backend levantado**: borra `target/classes` bajo el proceso vivo, el backend se cae, y la suite e2e falla entera como si el código se hubiera roto.
