---
name: arquitectura
description: CentralDungeon's whole architecture in one place — the pinned stack and its versions (§1), backend layers, DTOs, API contract and security (§2), frontend structure, types, state, i18n and forms (§3), the data model, DDL, migrations and business rules (§4), how both sides are tested (§5), how the code is documented with Javadoc and JSDoc (§6), the step-by-step procedures for a new endpoint, a new component or screen, and an @Entity change (§7), and configuration with .env and production deployment (§8). Use before writing, changing or reviewing any code in backend/ or frontend/, before touching an @Entity, a migration, a query or a business rule, before writing tests, and whenever code or an ADR in docs/adr cites "arquitectura §n" or roles-y-alcance.md.
---

# Arquitectura

Cómo se escribe CentralDungeon, de punta a punta. **Es la fuente de sus reglas**: las ADRs de `docs/adr/` y los docs citan estas secciones por número (`arquitectura §2.3`); el código no las cita (ADR-01 «Proyecto, proceso y conocimiento» §12 «La documentación del código se explica sola»). Hasta ADR-01 §5 eran siete skills —`arquitectura-backend`, `arquitectura-frontend`, `modelo-datos`, `tests-java`, `nuevo-endpoint-java`, `nuevo-componente-react` y `er-diagram-sync`—; se juntaron porque ninguna se entendía sin las otras, y **los números viejos se conservaron**, de modo que una cita antigua sigue encontrando su sección:

- el backend sigue siendo §2 y el frontend §3;
- el modelo de datos lleva el prefijo `4.`: el viejo `modelo-datos` §5 es §4.5;
- el testing pasó a §5 (el viejo §2.7 es §5.1 y el §3.4 es §5.2);
- la documentación del código pasó a §6 (el viejo §2.8 es §6.1);
- los procedimientos son §7.

Y desde ADR-01 §5 absorbió tres documentos de `docs/`, también con su numeración: **`docs/arquitectura.md` §1** (el stack) es §1, su §5 (la deuda del proyecto viejo) es §1.4 y su §6 (configuración y despliegue) es §8; **`docs/modelo-datos.md` §2 y §3** (lo que cambió del schema heredado y el ER) son §4.2 y §4.3, con el mismo prefijo `4.`.

El stack y sus versiones fijadas son §1; el porqué de cada regla, en la `ADR-NN §k` que se cita al lado. **Lo visual —tokens, componentes, clases de patrón— es de la skill `diseno`**, y **el entorno local y sus trampas, de `entorno-local`**.

## Reglas fijas — backend (§2)

1. **Paquete por feature, no por capa.** Todo el dominio vive en `com.centraldungeon.features.<feature>/` (hoy: `approvals`, `auth`, `catalogs`, `dashboard`, `files`, `notifications`, `profiles`, `queue`, `registrations`, `settings`, `tables`, `tasks`, `users`), con sus capas adentro. Lo transversal, y lo que no es dominio aunque tenga endpoint (`health`), va en `common/`; la raíz tiene solo `CentralDungeonApplication`, `common/` y `features/` (ADR-04 «Backend y contrato de la API» §1 «El código se organiza por feature, con las capas adentro»). → §2.1
2. **El controller nunca llama a un repository.** Siempre pasa por un service, aunque sea una lectura trivial. → §2.2
3. **Una `@Entity` nunca cruza la frontera HTTP.** Entrada y salida son `record` en `dto/`, con sufijo `Request` o `Response`. **Nada de tipos abiertos**: ni `Map<String, Object>`, ni `Object`, ni `ResponseEntity<?>`. Listado y detalle son DTOs distintos (`…SummaryResponse` / `…DetailResponse`). → §2.3
4. **El service es dueño de la transacción** (`@Transactional`, o `readOnly = true` en lectura) y de la lógica de negocio, incluida la que antes vivía en triggers (§4.5). → §2.2
5. **El repository es una interfaz `JpaRepository<Entity, String>`** —o `<Entity, XxxId>` en las tablas puente con clave compuesta (`MasterId`, `TableTagId`…)—, sin lógica y sin `@Transactional`. Todo `@Query` lleva **parámetros nombrados** (`:tableId` + `@Param`), nunca posicionales ni concatenación (ADR-03 §2). **Una página se arma con un número fijo de consultas, nunca con una por fila** (sin N+1), y se mide en el IT. → §2.2
6. **Errores**: excepciones de `common/exception`, nunca `null` para decir «no existe». El `GlobalExceptionHandler` las traduce a `ProblemDetail` con **un código y sus parámetros**, nunca con una frase: la frase la arma el frontend (ADR-23 §3). → §2.5
7. **Las colecciones van siempre paginadas** (`?page=&size=&sort=`) y devuelven `PageResponse`, con orden por defecto y desempate por `id` (ADR-04 §6). → §2.5
8. **El actor sale del JWT** vía `@AuthenticationPrincipal`, **nunca** de un parámetro de ruta (ADR-05 §5). → §2.6
9. **El rol no es la pertenencia** (ADR-05 §5, ADR-06 §4). Todo acceso a un recurso concreto filtra por el actor: o el actor va en el `WHERE`, o el service verifica la pertenencia **antes** de tocar nada. **Negar no confirma**: lo que el actor no puede ver es `404`, y `403` es solo de lo que ve y no puede hacer, comprobados en ese orden y antes del `409` (ADR-05 «Seguridad, sesión y login» §10 «Negar no confirma: lo que el actor no puede ver es `404`, y `403` es solo de lo que ve y no puede hacer»). Roles y `status` se releen de la base en cada request, y una cuenta bloqueada recibe `401` con el código `ACCOUNT_BLOCKED` en todo endpoint y en el refresh (ADR-05 «Seguridad, sesión y login» §3 «El JWT afirma identidad; roles y `status` se leen de la base con una caché de 60 s»). Las listas propias filtran por el actor y responden `200` también fuera de su contexto: por el contexto, el `403` es solo de lo que pide un rol (ADR-20 §1). → §2.6
10. **No se abstrae por parecido.** Una interfaz, solo si hay más de una implementación real; una clase abstracta, solo si la misma forma ya se vio repetida idéntica en 3+ features. **El controller es concreto** (ADR-04 §2), y su `@PreAuthorize` va en el método y enumera sus roles, sin `RoleHierarchy` (ADR-05 §4). → §2.4, §2.6
11. **La respuesta exitosa es el DTO desnudo**, sin envoltura (ADR-04 §3). → §2.5
12. **Stack**: Java 25 / Spring Boot 4.1, Jackson **3** (`tools.jackson.*`) y **JSpecify** para lo nullable (`arquitectura` §1.1).

## Reglas fijas — frontend (§3)

13. **Feature-first, con las pantallas aparte.** Lo de dominio va en `src/features/<dominio>/`; **las páginas van en `src/routes/`**. Algo sube a la capa transversal de la raíz recién **cuando una segunda feature lo necesita**. → §3.1.1, §3.1.2
14. **Una feature nunca importa de otra.** Una pantalla compone dominios con bloques `…Section` que reciben un **id**, no la entidad. La raíz puede importar el barrel de una feature, nunca una ruta interna, y `features/help` solo `import type` (ADR-19 §1). → §3.1, §3.1.5
15. **Superficie pública** en `features/<dominio>/index.ts`, que es el único barrel (ADR-19 §1). El `components/` de una feature es plano y va con sufijo. → §3.1.3, §3.1.4
16. **Ruteo**: la página exporta `Component`, se registra con `lazy` bajo su layout con su segmento literal, y **todo enlace sale de un builder de `config/paths.ts`** (ADR-19 §10). Cada layout de contexto se cierra con `RequireContext`, que redirige a `/` a quien no tiene el contexto (ADR-20 §2). Eso decide qué se ve, no qué se permite: la autorización es del backend (ADR-20 §1). → §3.1.6
17. **Tipos**: un espejo escrito a mano por cada `…Response` (ADR-02 §3); lo que arma el frontend se deriva del tipo que ya existe, nunca se re-declara. Los enums son uniones de literales. Nunca `any`. → §3.2
18. **Datos de servidor, solo con TanStack Query**, con query keys de la fábrica; el `staleTime` es el default del `QueryClient` y una query declara el suyo, de `config/query.ts`, solo cuando es otro (ADR-18 §2). Nada de `useEffect` + `fetch`, y ninguna respuesta de la API en Context o Zustand. **HTTP**, solo por `api/client.ts`. → §3.3
19. **Estado de UI**: local por defecto; Zustand solo si es global y plano (ADR-19 §5). **Formularios**: react-hook-form + zod; el `…Dialog` monta su formulario y es dueño de su mutación (ADR-19 §6). **Fechas**: `lib/date.ts` (ADR-19 §7). → §3.3
20. **Textos**: ningún string visible en el JSX. Todo pasa por `t()`, con la clave en `es` **y** en `en` en el mismo commit (ADR-23 §1, §2); el español, latinoamericano y tuteado (ADR-23 «Textos e idiomas» §2). → §3.3
21. **Estilos**: tokens del `@theme` y **patrones con nombre** (ADR-21 §5). Ningún valor suelto, y ninguna combinación de utilidades que cumpla un papel de diseño escrita a mano en una pantalla. El catálogo es de la skill `diseno`. → §3.3

## Reglas fijas — modelo de datos (§4)

22. **Ninguna regla de negocio vive en la base** (regla dura 8, ADR-03 §1): ni triggers ni stored procedures. §4.5 dice en qué service vive cada una.
23. **Las invariantes que MySQL no puede expresar las sostiene el service con un lock**: un solo `Primary` vivo por mesa (ADR-06 §3), una postulación activa por par (ADR-09 §1), el cupo (ADR-09 §3), la plataforma nunca sin `Owner`. **El lock es la primera sentencia de la transacción**, y si la fila a bloquear sale de otra, el método va en `READ COMMITTED` (ADR-06 «Roles y alcance» §2 «La plataforma nunca se queda sin `Owner`, y toda invariante con lock lo toma antes de leer lo que decide»). Antes de escribir una, se mira cómo lo hace la que ya existe. → §2.2
24. **Una fila `Deleted` es invisible en todos los caminos de lectura** (ADR-03 §7), salvo como sujeto de un pedido de `approval_requests`, que sigue diciendo de quién y de qué mesa (ADR-16 «Pedidos con aprobación y bandeja de admins» §2 «La referencia a la entidad afectada es polimórfica y la integridad es del service»), y **lo derivado no se guarda** (ADR-03 §1, ADR-14 §3).
25. **Todo cambio de schema es una migración Flyway nueva** (regla dura 9), con el procedimiento de §7.3. **Una migración aplicada no se toca ni en sus comentarios**: el checksum cubre el archivo entero. Toda búsqueda y reemplazo masivo sobre `backend/src` **excluye `db/migration/`**.
26. **Dos «owner» que no son lo mismo**: el rol de plataforma `Owner` y `masters.master_type = 'Primary'` (ADR-06 §1, §3). La línea entre `Admin` y `Owner` está en `references/modelo-datos/roles-y-alcance.md` §3.
27. **Campañas y Temporadas están fuera de v1** (regla dura 13, ADR-07 §10); lo que falta resolver está en §4.7.1.

## Reglas fijas — testing y documentación (§5, §6)

28. **Toda regla de negocio llega con su test unitario**, y lo que depende del motor real, con su IT de Testcontainers. **Todo endpoint tiene su fila en la matriz de roles**, con el esperado escrito desde los documentos y nunca desde su `@PreAuthorize` (ADR-24 §4). Las pantallas llevan Vitest si tienen lógica, y los flujos críticos, Playwright contra el backend real. → §5
29. **Todo lo público lleva su bloque, en inglés**: Javadoc en el backend (getters y cada componente de un `record` incluidos) y JSDoc en todo `export` del frontend. Dice qué hace y por qué con palabras propias, sin citar ADRs, skills, reglas ni fases (ADR-01 «Proyecto, proceso y conocimiento» §12 «La documentación del código se explica sola»), y se actualiza en el mismo cambio que la firma. → §6

## El detalle, por sección

Se lee la referencia de la sección que se está tocando; no hace falta leerlas todas.

| § | Qué cubre | Archivo |
|---|---|---|
| 1 | **Stack y versiones fijadas**: backend (1.1), frontend (1.2), política de versiones (1.3), deuda del proyecto viejo (1.4) | [`references/stack.md`](references/stack.md) |
| 2.1 | El árbol de paquetes, qué va en cada capa y qué en `common/` | [`references/backend/paquetes.md`](references/backend/paquetes.md) |
| 2.2 | Reglas por capa: controller, service, repository, entity, mapper | [`references/backend/capas.md`](references/backend/capas.md) |
| 2.3 | DTOs: tipado explícito, validación, nombres | [`references/backend/dtos.md`](references/backend/dtos.md) |
| 2.4 | Interfaces y clases abstractas | [`references/backend/abstraccion.md`](references/backend/abstraccion.md) |
| 2.5 | Contrato de la API: rutas, status, paginación, `ProblemDetail` | [`references/backend/contrato-api.md`](references/backend/contrato-api.md) |
| 2.6 | Seguridad: sesión, JWT, pertenencia, autorización por método | [`references/backend/seguridad.md`](references/backend/seguridad.md) |
| 3.1 – 3.1.6 | Estructura del frontend, nombres, feature ≠ pantalla, ruteo y guardias | [`references/frontend/estructura.md`](references/frontend/estructura.md) |
| 3.2 | Modelo de tipos | [`references/frontend/tipos.md`](references/frontend/tipos.md) |
| 3.3 | Datos, paginación, query keys, cliente, estado, caché, sesión, i18n, formularios, fechas, estilos | [`references/frontend/reglas.md`](references/frontend/reglas.md) |
| 4.1 | Convenciones del schema | abajo |
| 4.2 y 4.3 | Qué cambió respecto del schema heredado, y **el diagrama entidad-relación**, que se actualiza con cada `@Entity` | [`references/modelo-datos/historia-y-er.md`](references/modelo-datos/historia-y-er.md) |
| 4.4 y 4.6 | El DDL de `V1__baseline.sql`, literal, la tabla de migraciones posteriores y el seed | [`references/modelo-datos/ddl.md`](references/modelo-datos/ddl.md) |
| 4.5 | Reglas de negocio por subsistema y el service donde vive cada una | [`references/modelo-datos/reglas-negocio.md`](references/modelo-datos/reglas-negocio.md) |
| 4.7 | Fuera de v1; §4.7.1, Campañas y Temporadas | [`references/modelo-datos/fuera-de-v1.md`](references/modelo-datos/fuera-de-v1.md) |
| — | **Roles y alcance**: la matriz `Admin`/`Owner` (§3), las rebanadas de F3 (§4–§7) | [`references/modelo-datos/roles-y-alcance.md`](references/modelo-datos/roles-y-alcance.md) |
| 5 | Testing: backend (5.1), frontend (5.2), e2e (5.3) | [`references/testing.md`](references/testing.md) |
| 6 | Documentación del código: Javadoc (6.1), JSDoc (6.2) | [`references/documentacion.md`](references/documentacion.md) |
| 7 | Procedimientos: nuevo endpoint (7.1), nuevo componente o pantalla (7.2), cambio de `@Entity` (7.3) | [`references/procedimientos.md`](references/procedimientos.md) |
| 8 | Configuración con `.env` (8.1) y despliegue en producción (8.2) | [`references/despliegue.md`](references/despliegue.md) |

El diagrama entidad-relación general es §4.3, y los de cada subsistema en `docs/diagramas/11`–`16`.

## 4.1 Convenciones del schema

| Tema | Convención | Ref. |
|---|---|---|
| Nombre de tabla | `snake_case`, plural, minúsculas | — |
| Nombre de columna | `snake_case` singular. FK = `<entidad_singular>_id` | — |
| Clave primaria | Siempre `id`, `VARCHAR(64)`, UUID v7 generado en la aplicación | ADR-03 §4 |
| Enums | Columna `VARCHAR(32)` + `enum` de Java con `@Enumerated(EnumType.STRING)`. Nunca el tipo `ENUM` de MySQL | ADR-03 §5 |
| Borrado | **Soft delete**: columna `status` con el valor `Deleted` **y** `deleted_at DATETIME NULL` con la fecha. Toda lectura filtra por estado | ADR-03 §7 |
| Cascadas | Se resuelven en el **service layer**, nunca con `ON DELETE CASCADE`. Un borrado arrastra a sus dependientes con la **misma** marca de tiempo, en una transacción | ADR-03 §7 |
| Fechas y horas | **Todo en UTC.** Ninguna tabla guarda una zona horaria salvo `users.time_zone`, la preferencia privada de cada persona (un id IANA, nulo si aún no eligió): la conversión a hora local la hace el frontend con esa zona o, sin ella, con la del navegador | ADR-03 §6 |
| Timestamps | `created_at DATETIME NOT NULL`, `updated_at DATETIME NULL`, `deleted_at DATETIME NULL` donde aplique | ADR-03 §7 |
| Texto enriquecido | `LONGTEXT` en la tabla que lo necesita. **Nunca** una fila de `files`. Se sanitiza al guardar y al servir | ADR-03 §8 |
| Charset | `utf8mb4` / `utf8mb4_unicode_ci` | — |

**Las referencias polimórficas** (`approval_requests.entity_id`) no tienen FK: su integridad es del service y de la verificación periódica que exige ADR-16 §2.
