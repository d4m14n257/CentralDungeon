---
adr: 7
titulo: "Mesas: ciclo de vida"
estado: Vigente
actualizada: 2026-12-13
absorbe: [7, 24, 27, 32, 129, 163, 165, 171, 175, 180, 196, 216, 226, 229, 230, 245, 265]
---

# ADR-07: Mesas: ciclo de vida

> Cómo nace, se revisa, se abre, se pausa, busca jugadores en curso, se cierra y se borra una mesa, qué exige para existir y quién la dirige. Las reglas que esto produce las aplica la skill `arquitectura` (`reglas-negocio.md` §Mesa y el modelo de §4). La skill dice *cómo* se escribe; esta ADR, *qué* se decidió y *por qué*.

## §1 La mesa tiene una máquina de estados formal, y toda transición deja rastro

**Decisión.** `GameTableStatus` tiene trece valores: `Draft`, `Unassigned`, `Preparation`, `ChangesRequested`, `Opened`, `InProgress`, `PauseRequested`, `Pause`, `FinishRequested`, `CancelRequested`, `Finished`, `Canceled` y `Deleted`. La mesa de un master nace en **`Draft`** —no aparece en ningún listado ni avisa a nadie— y `POST /{id}/submit` la manda a `Preparation`, donde un admin la **aprueba** (`Opened`) o **pide cambios** (`ChangesRequested`, y el master la reenvía). La de un admin nace `Unassigned` (ADR-06 §7). El master edita **solo en `Draft` y `ChangesRequested`**: `Preparation` no es editable. `start` lo hace el `Primary`. **Finalizar y cancelar una mesa que ya es pública los pide el `Primary` y los decide un admin** (§13): el `Primary` cancela directo solo antes de `Opened`, y un admin finaliza y cancela directo. Cancelar es "pertenencia o rol" y se resuelve en el service. Toda transición no declarada es `409`, y toda transición real se escribe en `table_status_changes` desde un único método privado que es el que de verdad mueve el estado; las sensibles llevan justificación. **Una mesa que nunca fue pública** —`Draft`, `Unassigned`, `Preparation`, `ChangesRequested`; `GameTableStatus.wasNeverPublic()`— **la leen solo sus masters y los admins** (`MasterService.canOversee`, ADR-06 §8: el admin ve y edita también los `Draft`). Para cualquier otro es el mismo `404` que una mesa borrada (ADR-03 §7) o vetada (ADR-09 §4), en todas las lecturas que pasan por `TableVisibilityService.requireVisible`: el detalle, sus sesiones, sus peticiones, postularse, que en una mesa en revisión es ese `404` y no un `409`, y el historial de estados (`GameTableService.getStatusHistory`): a quien no la dirige ni es admin le responde el mismo `404` que el detalle cuando la mesa le es invisible —borrada, vetada o nunca pública—, y el `403` solo sobre una mesa que puede ver. `GameTableService.delete` usa el mismo método para decidir qué se borra y qué se cancela (§6).

**Por qué.** El schema heredado tenía los estados pero ninguna regla sobre quién pasa de cuál a cuál ni dónde queda el motivo. `Opened` lo mueve el admin al aprobar, nunca el propio master. `Preparation` significaba a la vez «la estoy escribiendo» y «la estoy esperando», y el master podía reescribir una mesa mientras un admin la leía; separarlas da la regla: se edita cuando la mesa es tuya, antes de mandarla o cuando te la devuelven. Enviar es deliberado y no automático al crear, porque una mesa se escribe en varias sentadas. El admin no tiene borrador porque revisar es su trabajo. Un único método de transición impide que una nueva se agregue sin dejar su rastro. Que el admin vea los `Draft` es la regla general de ADR-06 §8: moderar exige ver todo. El resto no: filtrar solo borradas y vetadas deja que cualquiera con el id lea una mesa en revisión o a medio escribir; un `403` confirmaría que existe, así que es el mismo `404`. El historial de estados entró en la lista en F4.3 «Integridad», por la revisión de seguridad: le respondía `403` a cualquiera sobre una mesa que el detalle le negaba con `404`. Los cuatro estados están en un solo método porque «nunca fue pública» decide a la vez quién la lee y si se borra o se cancela, y dos copias de la lista divergen.

Los dos estados `…Requested` del cierre entraron el 2026-12-11 (§13).

*Antes: #27, #163, #245.*

## §2 La pausa del master necesita aprobación, y las justificaciones de moderación no son comentarios

**Decisión.** Las justificaciones de moderación —mesa rechazada y por qué, pedido de correcciones, motivo de pausa, motivo de cancelación— van en su propia tabla, **separadas de `comments`**. La pausa que pide un master **no es efectiva hasta que un admin la aprueba**: la mesa pasa a `PauseRequested` y sigue corriendo hasta que el admin resuelve (ADR-16 §1). **Pedir la pausa apaga la búsqueda de jugadores** (§11), como toda salida de `InProgress`, y un rechazo que devuelve la mesa a `InProgress` no la vuelve a encender. La pausa que inicia un admin es inmediata, pero también se justifica. `Pause` y `Canceled` exigen justificación. **Reanudar es solo del admin** (`POST /game-tables/{id}/resume`, `hasAnyRole('ADMIN','OWNER')`): ningún master, tampoco el `Primary`, reanuda su mesa. Si un admin cancela directo una mesa en `PauseRequested`, el pedido de pausa queda rechazado en la misma transacción (§13).

**Por qué.** `comments` es opinión entre personas y alimenta el karma (ADR-11 §1, §2); mezclar actos administrativos lo contaminaría. La pausa del admin se justifica igual para que el resto de los admins vea el motivo. Quién reanuda se fijó el 2026-11-10, al correr F4.2 «La matriz de roles», como responde el código: los documentos se contradecían —ADR-18 «Notificaciones y tiempo real» §3 decía que la reanudación la podía hacer un master, y ADR-21 «Diseño visual e interacción» §10 «Las decisiones sobre una entidad van en su aviso de estado, con las destructivas aparte» y la rebanada F3.4 «Pausa y veto» la daban solo al admin—, y el usuario eligió la que ya estaba construida. Que pedir la pausa apague la búsqueda sale de §11: la búsqueda pertenece a una estadía en `InProgress`, y pedir la pausa es salir de ella. Finalizar y cancelar una mesa pública siguen el mismo patrón, con sus propios estados (§13).

*Antes: #32.*

## §3 Una mesa no se crea sin decir qué, dónde y cuándo; abrirla no exige calendario

**Decisión.** `create` y `update` exigen **al menos un sistema, una plataforma, un tag y una franja de agenda**, con un código cada uno (`TABLE_NEEDS_SYSTEM`, `TABLE_NEEDS_PLATFORM`, `TABLE_NEEDS_TAG`, `TABLE_NEEDS_SCHEDULE`). La validación va **después** de autorizar. No aplica a `createUnassigned`: la mesa de un admin sin master es un borrador con nombre (ADR-06 §7). Tampoco al borrador que crea aprobar un `TableOpen`, que nace solo con el nombre que se pidió y su master lo completa al editarlo (ADR-16 «Pedidos con aprobación y bandeja de admins» §9 «Aprobar `TableOpen` crea un borrador a nombre de quien lo pidió»). El wizard corta en el paso que puede arreglarlo, y la duración de cada franja se escribe en un `input[type=time]` en vez de elegirse de horas redondas (ADR-08 §1). En cambio, una mesa sin `start_date`, sin agenda o sin `total_sessions` **se abre igual, con cero sesiones**: materializar es consecuencia de abrir, no requisito. En el frontend, los mensajes de zod se traducen con un `customError` global (`config/zodErrors.ts`), y los días de la semana van con mayúscula inicial en los dos idiomas, capitalizando con el locale.

**Por qué.** Es regla de negocio y no comodidad de formulario, por eso vive en el backend. Autorizar primero evita que quien no dirige la mesa reciba un `400` sobre su agenda en vez de un `403`. El tag es obligatorio porque una mesa que nadie puede encontrar por tema es peor que el tag de relleno que después un admin fusiona (ADR-12 §2). 45 minutos y 2 h 45 son sesiones reales. Exigir calendario para **aprobar** sería una compuerta nueva sobre el flujo del admin decidida de costado. El mapa global de zod evita acordarse de un `t()` en cada `.min()` (regla dura 18); un día es una etiqueta de selector, nunca una palabra dentro de una oración.

*Antes: #196, #226, #229.*

## §4 `start_date` es un día, no un instante, y el wizard muestra lo ya resuelto

**Decisión.** `game_tables.start_date` es `DATE` (`LocalDate`), se carga con un input de fecha y se llama **«Comienza a partir de»**. Solo dice desde qué día buscar: la hora de cada sesión sale de la agenda (ADR-08 §3). Se formatea fijado a UTC para que no se mueva. El dashboard marca `ReadyToStart` cuando **llegó el día**. El indicador de pasos del wizard (`components/WizardSteps.tsx`) tiene tres estados —hecho, actual, pendiente— sobre una barra de progreso; cada paso es un botón, y un salto hacia adelante aterriza en **el primer paso que falta completar**.

**Por qué.** La hora no definía ninguna sesión y su único efecto era invisible: decidir si una franja de ese mismo día contaba, y fallaba en el caso natural —si la franja caía más temprano ese día en UTC (ADR-03 §6), la primera sesión se iba una semana—. Además un instante en UTC se lee como otra fecha según dónde estés; una fecha es el mismo día en toda LatAm y Europa. Una lista numerada dice dónde estás pero no qué dejaste resuelto, y frenar en el primer paso incompleto deja al master donde puede arreglarlo.

*Antes: #230.*

## §5 El cupo es `max_players`, con un tope de plataforma que gatea la escritura

**Decisión.** `game_tables.max_players` es el límite de jugadores; el conteo actual se deriva con `COUNT` (ADR-03 §1) y se compara en el service al aceptar. Hay un tope de plataforma, `tables.max_players_cap` (arranca en **12**, configurable sin desplegar, ADR-17 §3), aplicado en `GameTableService` en el punto por el que pasan `create`, `createUnassigned` y `update`: por encima es `400 MAX_PLAYERS_ABOVE_CAP` con el tope en los parámetros. **No achica nada existente**: una mesa por encima del tope sigue viva y se rechaza su próxima edición.

**Por qué.** El schema heredado nunca tuvo límite; su `players` era un conteo mantenido por trigger. Sin tope, `@Positive` dejaba crear una mesa para dos mil millones de personas, y un ajuste sobre un límite inexistente es una perilla desconectada. Va en el service y no en un `@Max` porque una anotación es una constante. Gatea la escritura y no la lectura para que bajar el tope no deje mesas en un estado que crearlas nunca habría alcanzado.

*Antes: #24, #265.*

## §6 Se borra lo que nadie vio; lo demás se cancela

**Decisión.** Una mesa se **borra** solo mientras nunca fue pública —`Draft`, `Unassigned`, `Preparation`, `ChangesRequested`— **y no tiene postulaciones activas** (`Candidate` o `Player`). Todo lo demás se **cancela**, con motivo, y queda visible como cancelada. El borrado es lógico (ADR-03 «Modelo de datos y persistencia» §7 «El borrado es lógico, con fecha, y la cascada la hace el service»): `status = 'Deleted'` + `deleted_at`, y `GameTableService.delete` arrastra en la misma transacción, **con la misma marca de tiempo**, todo lo que cuelga de la mesa:

| Qué | Estado que toma | Quién lo marca |
|---|---|---|
| `masters` | `Deleted` | `MasterService.softDeleteAllOfTable` |
| `table_registrations` | `Deleted` | `GameTableService.delete` |
| `table_files` | `Deleted` | `TableFileService.detachAllOfDeletedTable` |
| `task_files` de sus peticiones | `Detached` | `TableFileService.detachAllOfDeletedTable` |
| `table_systems`, `table_tags`, `table_platforms` | `Removed` | `TableCatalogService.removeAllLinks` |

La transición queda en `table_status_changes`. Lo hace el `Primary` o un admin, `DELETE /api/v1/game-tables/{id}` devuelve `204` y **toda lectura y toda transición la trata como inexistente** (`404`): los dos `lockTable` —el de `GameTableService` y el de `RegistrationService`— filtran `Deleted` y responden `404`, nunca un `409` que diga su estado, y el historial de estados (`getStatusHistory`) de una mesa borrada es `404` también para un admin. Regla general: cada etapa que agrega una entidad decide y construye su borrado en esa misma etapa.

**Por qué.** Cancelar una mesa que otros vieron, a la que se postularon o en la que jugaron es el registro de algo que pasó, y de su cierre cuelgan la ventana de visibilidad (ADR-10 §2) y el karma (ADR-11 §9). Un borrador que nadie vio no tiene nada de eso, y obligar a cancelarlo llena la lista de mesas "canceladas" que no existieron para nadie. La condición de "sin postulaciones" cierra el hueco: si hay alguien esperando o jugando, manda el hecho y no el estado; una postulación retirada o rechazada no impide borrar. La cascada a archivos, plantillas y catálogo la decidió el usuario el 2026-11-11, en F4.3 «Integridad»: con solo `masters` y `table_registrations`, una mesa borrada seguía apareciendo entre los usos de un archivo, inflaba el conteo de usos de un valor de catálogo y dejaba a su archivo fuera de la purga (ADR-13 «Archivos: modelo y almacenamiento» §3 «No hay cuota por usuario: el costo se contiene reutilizando, purgando y con un tope por archivo»). Se arregla en el borrado, un solo lugar, y no filtrando la mesa borrada en cada lectura que mira esos vínculos. Un `409` sobre una mesa borrada confirmaría que existe, que es justo lo que el `404` de toda lectura niega.

*Antes: #175.*

## §7 `closed_at` se sella al cerrar la mesa, una sola vez

**Decisión.** Al entrar en `Finished` o `Canceled`, `GameTableService` sella `game_tables.closed_at`. Si ya tiene fecha, ninguna transición posterior la mueve.

**Por qué.** `closed_at` arranca la ventana de visibilidad de perfiles (ADR-10 §2) y es lo que distingue una mesa cerrada ayer de una cerrada hace un año; una mesa que se cierra sin sellar la fecha del cierre no se cerró del todo.

*Antes: #180.*

## §8 Los masters de una mesa: el orden de los chips es el cargo, y quitar marca la fila

**Decisión.** Al asignar masters, el admin busca personas y cada elegido entra como chip: **el primero es el `Primary` y el resto `Secondary`**; tocar el chip de un `Secondary` lo asciende y el anterior baja, y quitar al `Primary` asciende al siguiente. El buscador es `GET /api/v1/users/search`, **solo `Admin`/`Owner`**, y nunca ofrece a alguien que no esté `Allowed`. El del `Primary` para sumar co-masters, `GET /api/v1/game-tables/{id}/master-candidates` (ADR-22 «Buscadores» §5 «El buscador de personas para sumar co-masters se acota a la mesa»), **no sirve para volcar el directorio**: exige un mínimo de caracteres en la búsqueda y devuelve como mucho un tope de resultados; los dos valores están en `arquitectura` §2.6. El diálogo vive en `routes/admin/` porque compone `users` y `tables`. `DELETE /api/v1/game-tables/{id}/masters/{userId}` marca la fila (`status = Deleted` + `deleted_at`); **solo el `Primary` quita**, al `Primary` no se lo puede quitar (`409`, primero se le pasa la mesa) y volver a agregar a la misma persona **revive su fila**. La pertenencia (`isMasterOf`, `isPrimaryOf`, la lista de masters y `hasManagedTables`) **filtra por estado**.

**Por qué.** Hay exactamente un `Primary` (ADR-06 §3): una lista ordenada lo expresa sin un segundo control y sin estado inválido posible. El buscador queda admin-only porque un directorio de personas no se abre más de lo que pide quien lo usa; abrirlo al `Primary` fue una decisión explícita: `/game-tables/{id}/master-candidates` (ADR-22 §5). Acotarlo a la mesa decide quién busca, no cuánto se lleva: el picker devolvía usuarios de toda la plataforma con su usuario de Discord, y cualquier `Primary` podía volcar la lista entera. El mínimo y el tope los decidió el usuario el 2026-11-18, en F4.4 «Seguridad». Sin filtrar por estado, un co-master quitado seguía autorizado. La fila se marca porque quién dirigió una mesa es un registro, y la PK `(game_table_id, user_id)` hace que revivir sea la única forma de volver a agregarlo.

*Antes: #165, #216.*

## §9 El explorador ordena por fecha, la mesa nueva primero

**Decisión.** `GET /api/v1/game-tables` toma `@PageableDefault(sort = {"createdAt", "id"}, direction = DESC)`. El default vive en el controller y no en el JPQL, así que un `?sort=` explícito lo pisa.

**Por qué.** Sin orden, MySQL devuelve el orden físico —las más viejas primero, por los UUIDv7— y una mesa recién publicada podía no entrar en la primera página, que es justo la que hay que ver.

*Antes: #171.*

## §10 Campañas y Temporadas están fuera de la v1, con el diseño cerrado

**Decisión.** No se construyen en v1 (regla dura 13); el diseño queda cerrado para que la v1 no tome decisiones que lo bloqueen. **Campaña**: una sola mesa de N sesiones dividida en bloques, con una entidad nueva `table_arcs` entre `game_tables` y `table_sessions`, porque **el reclutamiento es único**. **Temporada**: no es una entidad; es una columna `publish_at` en `game_tables` más un job que pasa la mesa a abierta cuando llega la fecha. Los puntos a resolver antes de construirlas están en la skill `arquitectura` §4.7.1.

**Por qué.** Construirlas bloquearía el arranque, y el schema original nunca las tuvo. Una campaña no agrupa varias mesas: si el grupo es el mismo los cuatro juegos, el jugador se postula **una** vez, así que es una mesa larga con estructura interna y no una FK. Abrir veinte mesas a la vez ya es posible con la bandeja de admins (ADR-16 §5); lo único que falta es que la salida no dependa de que alguien esté despierto a medianoche, y una entidad `seasons` modelaría el calendario de la comunidad sin que nada lo pida. Las dos son aditivas.

*Antes: #7, #129.*

## §11 Una mesa en curso puede buscar jugadores, y no es un estado

**Decisión.** Una mesa `InProgress` con lugar libre —por la causa que sea: alguien se fue, un veto, un cupo que nunca se llenó— puede **buscar jugadores**. Es una columna, `game_tables.seeking_players BOOLEAN NOT NULL DEFAULT FALSE` (`V15__table_seeking_players.sql`), y **no un valor de `GameTableStatus`**: no pasa por la máquina de §1, no deja fila en `table_status_changes` y no notifica a nadie.

- **Quién y cómo.** Cualquier master vivo de la mesa (`isMasterOf`, no solo el `Primary`), con `PUT /api/v1/game-tables/{id}/seeking-players` y `SetSeekingPlayersRequest(seeking)`. `GameTableService.setSeekingPlayers` toma el lock de la mesa primero y después comprueba que el actor la dirija (`403`), que esté `InProgress` (`409`) y, al encenderla, que tenga lugar libre (`409 TABLE_FULL`). Es idempotente.
- **Qué hace.** Mientras está encendida, la mesa **aparece en el explorador y acepta postulaciones** (ADR-09 «Postulaciones y veto» §3 «Una mesa llena no admite a nadie más, y al llenarse los candidatos restantes se rechazan en la misma transacción»). Las dos preguntas tienen una sola definición: `GameTable.acceptsApplications()` = `Opened`, o `InProgress` con la búsqueda encendida; el explorador (`GameTableSearchSpecification.forExplorer`) filtra lo mismo en el `WHERE` y **muestra solo las `Opened` y las `InProgress` que buscan**. La card y el detalle lo dicen (`seekingPlayers` en `GameTableSummaryResponse` y `GameTableDetailResponse`), y el botón «Buscar jugadores» / «Dejar de buscar» va en el aviso de estado de `/master/tables/:id` (ADR-21 «Diseño visual e interacción» §10 «Las decisiones sobre una entidad van en su aviso de estado, con las destructivas aparte»), deshabilitado con la mesa llena.
- **Cuándo se apaga sola.** Al llenarse el cupo por cualquiera de sus tres caminos —aceptar al último candidato, levantar un veto que devuelve a alguien como `Player`, o que un admin baje `max_players` hasta los jugadores que tiene— (`RegistrationService.onSeatsFilled`, ADR-09 «Postulaciones y veto» §3 «Una mesa llena no admite a nadie más, y al llenarse los candidatos restantes se rechazan en la misma transacción»), y al salir de `InProgress` por cualquier transición (`recordStatusChange`), incluido pedir la pausa (§2). **No vuelve sola**: ni al reanudar una pausa ni al rechazarse el pedido de pausa.

**Por qué.** Lo decidió el usuario el 2026-11-14, junto con el cambio del veto (ADR-09 §5): un veto aprobado libera un lugar en una mesa que ya juega, y `apply` exigía `Opened`, así que esa mesa no tenía forma de conseguir un reemplazo. El explorador, en cambio, listaba toda mesa `InProgress` aunque ninguna aceptara a nadie. Como columna, la mesa que busca sigue en curso, con su agenda y sus sesiones, y todo lo que pregunta por `InProgress` —la pausa, el choque de agenda, `LIVE_MINE_STATUSES`— sigue valiendo sin tocarlo. Que se apague al llenarse y al salir de `InProgress`, y que no vuelva sola, lo fijó el usuario con la decisión: la búsqueda pertenece a una estadía en `InProgress`. Que bajar el cupo también la apague lo decidió el usuario el 2026-11-15: es la misma mesa llena por otro camino, y una mesa sin lugar no tiene qué buscar.

## §12 La mesa tiene cuatro secciones opcionales de texto

**Decisión.** `game_tables` gana cuatro columnas, **`character_creation`**, **`what_to_expect`**, **`equipment`** y **`safety`**, `LONGTEXT` nulos: creación de personaje, qué esperar, equipo necesario y seguridad. Son texto enriquecido, sanitizado al guardar como `description` (ADR-03 «Modelo de datos y persistencia» §8 «El texto vive en su propia fila y no en `files`; el de la mesa es enriquecido, el de la postulación es plano»). Viajan juntas en un `record` **`TableSections`**, en el request de crear y editar y en el detalle. En el wizard van en el paso de identidad, **cada una detrás de su propio botón**, para no inflar el formulario. **Ninguna es requisito** para crear ni para enviar a revisión (§3).

**Por qué.** Un conjunto fijo y pequeño no justifica una tabla aparte con su cascada de borrado (§6): son cuatro columnas de la mesa. Los content warnings, que serían la quinta, no van acá: lo que se filtra es un tag con categoría (ADR-12 «Catálogos» §10 «Los tags tienen categoría y definición, y son del grupo»), no un texto. Lo decidió el usuario entre el 2026-11-23 y el 2026-11-24, en F4.5 «La revisión mano a mano» (S10 «Las secciones de la mesa»).

## §13 Finalizar y cancelar una mesa pública los pide el `Primary` y los decide un admin

**Decisión.** Finalizar y cancelar replican la pausa pedida de §2, cada una con su estado de espera y su tipo de pedido (ADR-16 «Pedidos con aprobación y bandeja de admins» §1 «Pedir y aprobar es un solo mecanismo, con justificación obligatoria»):

| Acto | Quién y desde dónde | Endpoint | Efecto |
|---|---|---|---|
| Pedir finalizar | El `Primary`, desde `InProgress` | `POST /api/v1/game-tables/{id}/request-finish` | `InProgress → FinishRequested` y un pedido `TableFinish`; aprobarlo lleva a `Finished` |
| Pedir cancelar | El `Primary`, desde `Opened`, `InProgress` o `Pause` | `POST /api/v1/game-tables/{id}/request-cancel` | `→ CancelRequested` y un pedido `TableCancel`; aprobarlo lleva a `Canceled` |
| Cancelar directo | El `Primary`, desde `Preparation` o `ChangesRequested`; un admin, desde cualquier estado vivo salvo `Draft`, también los tres `…Requested` | `POST /api/v1/game-tables/{id}/cancel` | `→ Canceled` |
| Finalizar directo | Solo un admin | `POST /api/v1/game-tables/{id}/finish`, `hasAnyRole('ADMIN','OWNER')` | `InProgress → Finished` |

Pedir lleva **motivo obligatorio** (`ChangeTableStatusRequest`) y mueve el estado y abre el pedido en una transacción. `POST /{id}/cancel` del `Primary` desde `Opened`, `InProgress` o `Pause` responde `409`: desde ahí se pide. `Draft` no se cancela: nadie la vio, así que se borra (§6). `Unassigned` no tiene `Primary`, así que la cancela un admin. **Si el admin rechaza, la mesa vuelve al estado del que salió**, leído del `from` de la fila de `table_status_changes` que la llevó al estado `…Requested`, sin columna nueva. **Cancelar directo cierra el pedido pendiente**: si un admin cancela una mesa en `PauseRequested`, `FinishRequested` o `CancelRequested`, el pedido que la tenía en espera —`TablePause`, `TableFinish` o `TableCancel`— queda `Rejected` en la misma transacción, con la justificación de la cancelación como nota y el admin como quien lo resolvió, y quien lo pidió recibe el `ApprovalRequestRejected` de siempre. **La mesa tiene un pedido pendiente a la vez**: con una pausa pedida, el master no puede pedir cancelar (`409`, porque `PauseRequested` no está entre los estados de origen) y espera la respuesta. Como toda salida de `InProgress`, pedir finalizar o cancelar apaga la búsqueda de jugadores, y el rechazo no la vuelve a encender (§11). Al aprobarse, el cierre sella `closed_at` como cualquier entrada en `Finished` o `Canceled` (§7).

**Por qué.** El cliente pidió que finalizar pase por revisión «por si alguien la finaliza solo para no pedírselo al admin» (C11 «Finalizar también pasa por revisión»). Cancelar tenía el mismo hueco (U8 «Cancelar una mesa en curso sin motivo»): desde `Opened` ya hay postulantes o jugadores, la cancelación es fuerza mayor y la revisa un admin; antes de eso nadie depende de la mesa y el `Primary` la cancela solo. Se eligieron estados nuevos, y no solo un pedido en la bandeja, para que la mesa muestre que espera respuesta, como ya hace la pausa. Un rechazo deja la mesa como estaba; como cancelar se pide desde tres estados, el de origen se lee del historial que la transición ya escribe. El admin finaliza y cancela directo porque es quien revisa. Lo decidió el usuario el 2026-12-11, en F4.5 «La revisión mano a mano». Que la cancelación directa cierre el pedido pendiente lo decidió el 2026-12-13, en la misma rebanada: el pedido quedaba `Pending` para siempre en la bandeja, y aprobarlo respondía `409` porque la mesa ya no estaba en el estado que esperaba; el hueco existía desde la pausa. Se descartó bloquear la cancelación del admin mientras hay un pedido, porque sumaba un paso sin ganar nada. Ese mismo día confirmó que, con una pausa pendiente, el master espera la respuesta antes de pedir otra cosa.
