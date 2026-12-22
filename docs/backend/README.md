# Backend de Yomio

API REST stateless de Yomio, construida con Java 21 y Spring Boot 4.1. Gestiona autenticación, catálogo, seguimiento, comunidad, notas, valoraciones y recomendaciones sobre PostgreSQL.

## Requisitos

- JDK 21.
- PostgreSQL 16.
- Maven no es obligatorio: el repositorio incluye Maven Wrapper.

## Arranque local

Desde la raíz del repositorio, inicia PostgreSQL:

```powershell
docker compose up -d postgres
```

Copia `.env.example` como `.env` y añade o ajusta estas variables para ejecutar la API fuera de Docker:

```dotenv
DB_URL=jdbc:postgresql://localhost:55432/tracker
DB_USERNAME=yomio
DB_PASSWORD=el-mismo-valor-de-POSTGRES_PASSWORD
JWT_SECRET=un-secreto-aleatorio-de-al-menos-32-bytes
CORS_ALLOWED_ORIGINS=http://localhost:5173
```

Después ejecuta:

```powershell
./mvnw.cmd spring-boot:run
```

En Linux o macOS usa `./mvnw spring-boot:run`. Por defecto, la API escucha en `http://localhost:8080` y el estado básico está en `GET /actuator/health`.

## Arquitectura

El código se encuentra en `src/main/java/com/code/DayTracker` y mantiene una arquitectura por capas:

```text
controllers  →  services  →  repositories  →  PostgreSQL
     ↓              ↓
    dto      models / integrations
```

- `controllers`: límites HTTP bajo `/api` y validación de DTOs.
- `services`: reglas de negocio, ownership y coordinación de operaciones.
- `repositories`: acceso JPA; las consultas privadas deben incluir al propietario.
- `dto`: contratos de entrada y salida; las entidades JPA no deben cruzar el límite HTTP.
- `security`: JWT, usuarios de Spring Security y rate limiting.
- `config`: CORS, seguridad HTTP, clientes y configuración transversal.
- `exceptions`: traducción centralizada de errores a respuestas JSON.
- `integrations`: clientes aislados para AniList, Kitsu y MangaDex.

La autenticación es stateless. El usuario se obtiene del contexto autenticado y nunca de un `userId` enviado por el cliente.

## Superficie de la API

| Ruta base | Responsabilidad | Acceso |
| --- | --- | --- |
| `/api/auth` | Registro, login, renovación y recuperación de contraseña | Público, salvo renovación y solicitud desde Ajustes |
| `/api/account` | Perfil y eliminación de cuenta | Autenticado |
| `/api/catalog` | Consulta y detalle del catálogo | Lectura pública |
| `/api/catalog-submissions` | Enviar una obra y consultar las propias propuestas paginadas | Autenticado |
| `/api/admin/catalog-submissions` | Cola de moderación, conteo y decisiones | `ADMIN` |
| `/api/catalog/refresh*` | Actualización del catálogo | `ADMIN` |
| `/api/releases/events` | Canal SSE de cambios de publicación | Autenticado |
| `/api/tracks` | Seguimiento de obras y progreso | Autenticado |
| `/api/wishlist` | Pendientes y transición a seguimiento | Autenticado |
| `/api/media/{mediaId}` | Notas, valoraciones y tendencias | Autenticado |
| `/api/community` | Comentarios, reacciones y reportes | Autenticado |
| `/api/recommendations` | Recomendaciones y preferencias | Autenticado |
| `/actuator/health` | Estado de la API sin consultar PostgreSQL por defecto | Público |
| `/actuator/health/liveness`, `/actuator/health/readiness` | Sondeos del proceso y disponibilidad de la API | Público |
| `/actuator/*` | Métricas y otros endpoints expuestos | `ADMIN` |

Esta tabla resume grupos de endpoints; los contratos concretos viven en los controladores y DTOs. No se publica todavía una especificación OpenAPI.

## Propuestas de contenido

La ruta privada `/catalog/submit` permite a cualquier cuenta enviar títulos de los cuatro formatos con sinopsis, estado de publicación y datos opcionales (año, unidades, portada y fuente HTTPS). El backend genera el propietario a partir de la autenticación. La portada es un enlace a una imagen externa y la API no descarga el recurso. Los enlaces de referencia se muestran en la revisión administrativa.

- `POST /api/catalog-submissions` devuelve 201 y crea una propuesta `PENDING` independiente del catálogo. `GET` en la misma ruta lista exclusivamente las propuestas de la cuenta autenticada con `page` y `size`. Admite `query` (título), `type` y `status`; filtra antes de paginar.
- `GET /api/admin/catalog-submissions` devuelve la cola pendiente paginada (filtros opcionales `query` por título/autor y `type`) y `GET /api/admin/catalog-submissions/count` devuelve `{"pending":N}`. `PUT /api/admin/catalog-submissions/{id}?version=N` permite corregir todos los datos de una propuesta pendiente, con las mismas validaciones que el alta. `PATCH /api/admin/catalog-submissions/{id}/review` acepta `{"decision":"APPROVED","version":N}` o `{"decision":"REJECTED","rejectionReason":"Motivo","version":N}`. El motivo admite hasta 1000 caracteres y se muestra solo en el historial del propietario. El motivo es obligatorio al rechazar desde la revisión con versión. El contrato anterior de revisión sin versión ni motivo sigue siendo válido para clientes existentes.
- La aprobación bloquea la propuesta durante la transacción, comprueba duplicados y crea una entrada de catálogo con el nombre de usuario del autor como atribución pública. Una decisión repetida es idempotente y una decisión incompatible devuelve 409. Solo las entradas aprobadas aparecen en el catálogo, seguimiento y recomendaciones.
- Tras cada propuesta, edición o decisión confirmada, el SSE existente envía `catalog-submissions-updated` a los administradores conectados. El evento carece de datos privados y provoca una reconsulta de la cola y del contador. La reconexión también reconcilia el estado.
- La migración V13 crea `catalog_submissions`, permite títulos sin ID de AniList y añade la FK de atribución. Las obras manuales no participan en el sincronizador AniList. La eliminación de una cuenta borra sus propuestas y retira su atribución de los títulos publicados, que siguen disponibles en el catálogo. Aplicar V13 sobre una base existente antes de publicar el frontend. V14 añade el motivo de rechazo (nullable para datos históricos) y la versión de moderación; las ediciones y decisiones con versión obsoleta devuelven 409.

## Configuración

Spring carga de forma opcional el archivo `.env` de la raíz. Las variables principales son:

| Variable | Obligatoria | Uso / valor predeterminado |
| --- | --- | --- |
| `DB_URL` | Sí | URL JDBC de PostgreSQL |
| `DB_USERNAME` | Sí | Usuario de aplicación |
| `DB_PASSWORD` | Sí | Contraseña de base de datos |
| `DB_HEALTH_ENABLED` | No | `false`; activa la comprobación de PostgreSQL en `/actuator/health` cuando se necesita explícitamente |
| `JWT_SECRET` | Sí | Firma JWT; mínimo 32 bytes |
| `SERVER_PORT` | No | `8080` |
| `JWT_EXPIRATION_MS` | No | `7200000` (2 horas) |
| `CORS_ALLOWED_ORIGINS` | No | Orígenes locales de Vite |
| `HIBERNATE_DDL_AUTO` | No | `update`; requiere endurecimiento antes de producción |
| `RATE_LIMIT_ENABLED` | No | `true` |
| `RATE_LIMIT_GENERAL_PER_MINUTE` | No | `120` |
| `RATE_LIMIT_AUTH_PER_MINUTE` | No | `10` |
| `BREVO_API_KEY` | Para enviar correo | Clave de la API de Brevo, solo en el backend |
| `BREVO_MAIL_FROM` | Para enviar correo | Dirección de un remitente verificado en Brevo |
| `PASSWORD_RESET_BASE_URL` | En producción | URL del formulario de recuperación en `https://yomio.nxdlabs.dev/reset-password` |

`POST /api/auth/login` espera `{"email":"lector@example.com","password":"…"}`. Este contrato sustituye al campo `username` del login. Coordina el despliegue del cliente y de la API. El registro y el sujeto de los JWT siguen usando el nombre de usuario.

`POST /api/auth/password-reset/request` recibe un correo y devuelve el mismo `202` para direcciones registradas y desconocidas. `POST /api/auth/password-reset/account` requiere JWT, no recibe cuerpo y usa el correo guardado del usuario autenticado. El mensaje incluye el enlace al formulario de cambio.

El correo de bienvenida y el de recuperación se envían por HTTPS con Brevo tras confirmar la transacción. Si falta la clave o el remitente, no se envía correo. El transporte SMTP anterior y sus variables ya no se usan. Los fallos de entrega se registran sin destinatario, token ni respuesta del proveedor. La cola vive en memoria y no reintenta envíos. Si falla un correo de recuperación, se puede solicitar otro enlace.

`application.properties` también expone opciones `CATALOG_*`, `ANILIST_*` y `KITSU_*` para programar y limitar las sincronizaciones externas.

En despliegues con Neon, HikariCP permite cero conexiones inactivas, las libera tras aproximadamente un minuto y desactiva los sondeos JDBC de mantenimiento. Usa `/actuator/health` o `/actuator/health/liveness` para las comprobaciones periódicas de la plataforma, con `DB_HEALTH_ENABLED=false`. Para comprobar PostgreSQL de forma puntual, consulta un endpoint de catálogo. Un arranque en frío de Neon puede añadir latencia a la primera petición.

## Restricción de contenido adulto

La preferencia `showAdultContent` se guarda por cuenta y vale `false` por defecto. `PUT /api/account/content-preferences` deriva el propietario del JWT autenticado y exige `{ "showAdultContent": true, "adultConfirmed": true }` para habilitarla. Para volver a ocultar títulos basta enviar `showAdultContent: false`. Se conserva la biblioteca privada y solo se devuelve la preferencia al titular de la sesión. La declaración de mayoría de edad no es una acreditación objetiva de la edad.

El backend aplica el filtro antes de la paginación del catálogo, al abrir fichas y traducciones, en seguimiento, pendientes, calendario, notas, valoraciones, comunidad y recomendaciones. La clasificación combina el indicador `isAdult` de [AniList](https://docs.anilist.co/reference/object/media) y el género Hentai. Las propuestas comunitarias requieren clasificación por quien propone y por quien modera. Administración puede revisar la clasificación de títulos manuales mediante `PUT /api/admin/catalog/{id}/adult-content`.

La migración `V15` marca las cuentas existentes como contenido adulto oculto y clasifica las obras con género Hentai. Las fichas anteriores sin clasificación quedan restringidas hasta su comprobación. `AdultClassificationWorker` consulta AniList en lotes de 50 identificadores, mantiene los errores sin publicar las fichas como contenido general y reintenta cuando corresponda. Los títulos manuales antiguos deben revisarse desde una cuenta administradora con acceso adulto explícitamente habilitado. Las modificaciones de clasificación invalidan las recomendaciones de inmediato y el cambio de preferencia reconstruye las vistas privadas de React.

Antes de publicar esta versión, ejecutar V15 y verificar que se ha revisado la clasificación de los títulos existentes. Configurar `VITE_LEGAL_EFFECTIVE_DATE` con la fecha de entrada en vigor real y publicar juntos `/terms`, `/legal` y `/privacy`; la revisión registrada para altas nuevas corresponde a `2026-12-22`. Las cuentas existentes no reciben una aceptación retroactiva de condiciones. Evaluar las obligaciones de garantía de edad aplicables y, si procede, integrar una prueba de mayoría de edad respetuosa con la privacidad antes de ofrecer contenido sexual explícito. Referencias oficiales [AEPD, principios de verificación de edad](https://www.aepd.es/guias/decalogo-principios-verificacion-edad-proteccion-menores.pdf) y [Comisión Europea, verificación de edad](https://digital-strategy.ec.europa.eu/en/policies/eu-age-verification).

## Sincronización de publicaciones y SSE

`ReleaseSyncWorker` ejecuta la sincronización de estrenos en segundo plano. `ReleaseSyncStore` contiene el acceso a PostgreSQL y el evento `ReleaseCatalogChanged` comunica los identificadores públicos modificados al servicio `ReleaseEventStream`. El refresco semanal sigue dedicado al catálogo general.

```mermaid
flowchart LR
    W[ReleaseSyncWorker] --> P[AniList / WEBTOON / K MANGA / LectorXD / MangaDex]
    W --> S[ReleaseSyncStore]
    S --> DB[(PostgreSQL)]
    W --> E[ReleaseCatalogChanged]
    E --> SSE[ReleaseEventStream]
    SSE --> R[React]
    R -->|REST autenticado| DBAPI[API de seguimiento]
    DBAPI --> DB
```

El worker carga una proyección de títulos en publicación, anunciados y en pausa cada seis horas. Conserva los próximos vencimientos en memoria, revisa hasta veinte títulos por turno y prioriza estrenos cercanos. Agrupa identificadores en AniList y confirma episodios publicados de WEBTOON inglés cuando AniList enlaza explícitamente esa edición. Para manga consulta el índice público de K MANGA (caché de seis horas), verifica el título y el identificador de serie y obtiene el número y la fecha de los últimos episodios de sus metadatos HTML. LectorXD aporta capítulos del listado público reciente (caché de una hora), mediante título/alias exacto, formato y enlace único; no consulta lectores, imágenes ni API privada. MangaDex sigue como respaldo cuando las fuentes anteriores no confirman un capítulo. Los avances son monotónicos para obras en publicación y el worker conserva sus escrituras condicionales y eventos tras el commit. KanX carece de un feed oficial de metadatos verificado, por lo que queda fuera de la automatización hasta disponer de acceso autorizado. Las obras terminadas o canceladas salen de la planificación. Las fechas futuras de manga y manhwa requieren una fuente editorial confirmada. La disponibilidad que ofrece MangaDex depende de su cobertura.

| Situación | Intervalo previsto |
| --- | --- |
| Anime con fecha próxima | Primera consulta cinco minutos después de la fecha anunciada y reintentos cada quince minutos durante las dos horas siguientes |
| Anime en publicación sin fecha cercana | Hasta seis horas |
| Manga y manhwa en publicación | Tres horas |
| Obra anunciada o en pausa | Veinticuatro horas, antes si dispone de fecha próxima |
| Fallo de AniList o HTTP 429 de MangaDex | Reintento después de una hora, con control independiente para ambos proveedores |
| Respuesta incompleta o fallo de un título | Tres horas |

Los intervalos dependen del tamaño de la cola y de la disponibilidad de los proveedores. Los accesos HTTP ocurren fuera de las transacciones. El worker agrupa exclusivamente los cambios y comprueba la proyección anterior al escribir, para descartar respuestas obsoletas de trabajos concurrentes. Tras persistir, publica un evento con los identificadores. La exploración también comunica los cambios de publicaciones detectados en el catálogo desde la última lectura, por ejemplo tras un refresco general. El recorrido periódico en memoria y los latidos SSE tienen cero consultas de base de datos. Una reconexión valida la sesión y reconcilia el estado REST. El frontend actualiza seguimiento y pendientes solo si un cambio afecta a sus obras, además de la ficha y el calendario que el usuario tenga visibles.

### Contratos HTTP

- `POST /api/catalog/refresh-release-progress` requiere ADMIN y devuelve HTTP 202 con `{"accepted":true}` al registrar el refresco. La ejecución empieza en el siguiente turno del worker y las solicitudes repetidas se agrupan. Si el worker está desactivado devuelve HTTP 503 con `{"accepted":false}`. El contrato de conteo síncrono anterior queda sustituido por esta aceptación asíncrona.
- `GET /api/releases/events` requiere `Authorization: Bearer <JWT>` y devuelve `text/event-stream`. Envía `ready` al conectar, `release-updated` con un array de IDs del catálogo (por ejemplo `[17,42]`) al persistir cambios y comentarios `keepalive` aproximadamente cada veinte segundos. Los IDs corresponden a títulos públicos. El stream dura hasta una hora o hasta la expiración del JWT, lo que ocurra primero. El cliente usa Fetch para conservar el header, se reconecta con espera creciente, recupera el estado al reconectar y se desconecta tras un minuto en segundo plano o al cerrar sesión.
- En Nginx se desactiva el buffering de la ruta SSE y se configura un timeout de lectura de 75 segundos. En Coolify o proxies externos hay que verificar que la respuesta llegue por fragmentos, con caché desactivada y timeout superior al intervalo de latidos.

### Configuración y operación

| Variable | Predeterminado |
| --- | --- |
| `RELEASE_SYNC_ENABLED` | `true` |
| `RELEASE_SYNC_DISCOVERY_HOURS` | `6` (mínimo 1) |
| `RELEASE_SYNC_TICK_MS` | `60000` |
| `RELEASE_SYNC_BATCH_SIZE` | `20` (máximo 50) |
| `RELEASE_STREAM_MAX_CONNECTIONS` | `200` por proceso |
| `RELEASE_STREAM_MAX_PER_USER` | `4` por usuario y proceso |

Mantén una instancia activa del worker durante esta fase. Con Neon, conserva la configuración de conexiones inactivas de Hikari y la salud sin consulta JDBC. Revisa las CU-h reales tras desplegar, especialmente durante la primera exploración del catálogo y los lotes de cambios. El plan de trabajos vive en memoria y se reconstruye cinco minutos después del arranque. Los cambios persistidos sobreviven al reinicio y las reconexiones recuperan el estado desde REST.

Para separar el worker en otro contenedor, mueve `ReleaseSyncWorker`, `ReleaseSyncStore` y los clientes remotos al nuevo proceso, activa el worker solo allí y sustituye la publicación local de `ReleaseCatalogChanged` y la solicitud de refresco por un transporte compartido. Añade exclusión distribuida o una cola con único consumidor, credenciales limitadas a las columnas públicas del catálogo y entrega duradera de eventos si se requiere recuperación inmediata de eventos perdidos. El navegador mantiene el mismo contrato SSE con la API. El worker y SSE reutilizan las columnas actuales de catálogo y carecen de migraciones propias.

## Recomendaciones híbridas personalizadas

El motor combina similitud de géneros, preferencias explícitas, señales de seguimiento y calidad pública del catálogo. Las señales incluyen favoritos, puntuaciones de obra, estado, progreso y antigüedad de la interacción. Las obras descartadas, las valoraciones bajas y los descartes explícitos reducen la afinidad. La selección de formatos actúa como filtro, y se admiten anime, manga, manhwa y películas.

```mermaid
flowchart LR
    R[React] --> A[GET /api/recommendations]
    A --> C[Caché LRU por ID de propietario]
    C -->|Fallo de caché| W[Executor de recomendaciones]
    W --> P[Proyección de historial y preferencias]
    W --> S[Caché de catálogo compartida]
    P --> M[RecommendationRanker]
    S --> M
    M --> C
    C --> R
```

El ranking personal combina hasta 50 % de afinidad de géneros, 20 % de similitud con obras del historial, 10 % de afinidad de formato y 20 % de calidad y popularidad. Los géneros negativos pueden restar hasta 25 puntos. Si el usuario aún no tiene señales positivas, se parte de calidad y popularidad del catálogo, con sus preferencias explícitas cuando estén disponibles. `matchScore` es una heurística de 0 a 100 y puede variar con el perfil. Las explicaciones identifican una preferencia real, una obra similar de su historial, un género aprendido, el formato o una selección de descubrimiento. El motor es determinista y cada explicación se puede abrir completa en el frontend.

### Contrato y aislamiento

- `GET /api/recommendations` conserva el array JSON con `media`, `explanation` y `matchScore`. Añade `reason` con el tipo de evidencia, título relacionado y géneros, que el cliente traduce al idioma activo. El endpoint permite filtros `type`, `genre`, `status`, `maxLength` e `includeFinished`. Mantiene la exclusión de la biblioteca y de obras descartadas explícitamente. `includeFinished=true` permite incluir obras completadas o abandonadas, salvo los descartes explícitos.
- Si hace falta calcular, la petición espera de forma asíncrona hasta diez segundos. Cuando el resultado sigue pendiente devuelve HTTP 202, `Retry-After: 4` y un array vacío. El cliente hace un máximo de dos reintentos, cancela solicitudes obsoletas al cambiar de filtro y ofrece volver a intentar cuando se agota ese presupuesto. La carga del seguimiento continúa independientemente.
- `POST /api/recommendations/{mediaId}/dismiss`, `GET /api/recommendations/preferences` y `PUT /api/recommendations/preferences` conservan sus rutas. Las preferencias admiten los cuatro formatos actuales. Los descartes y gustos usan escrituras idempotentes, y los cambios de seguimiento, pendientes, preferencias y eliminación de cuenta invalidan la caché del propietario tras el commit.
- El propietario se obtiene del principal autenticado (`AppUser.id`). Las consultas privadas y las entradas de caché usan ese ID estable. Los datos de otros usuarios quedan fuera del cálculo. El ranking queda en memoria y la respuesta tiene `Cache-Control: private, no-store`.

### Consumo de Neon y operación

| Variable | Predeterminado |
| --- | --- |
| `RECOMMENDATION_PROFILE_MINUTES` | `30` minutos de caché por propietario, mínimo 5 |
| `RECOMMENDATION_MAX_CACHED_USERS` | `128` entradas LRU por proceso, máximo 256 |
| `RECOMMENDATION_CATALOG_HOURS` | `6` horas para la instantánea pública compartida, mínimo 1 |
| `RECOMMENDATION_CANDIDATES_PER_FORMAT` | `1500` candidatos por formato, entre 100 y 3000 |

El executor dedicado tiene un hilo normalmente, un máximo de dos y una cola de 24 tareas. Las solicitudes simultáneas del mismo usuario comparten el cálculo. Una entrada válida se filtra en memoria, incluido el cambio de género o formato, y el motor no consulta PostgreSQL en ese recorrido. La autenticación JWT sigue utilizando la carga de usuario existente. Un cálculo nuevo lee tres proyecciones privadas (historial, gustos y descartes). La instantánea compartida ejecuta cuatro consultas acotadas por formato, una por cada tipo de obra, y se reutiliza entre usuarios. La puntuación y el ordenamiento suceden con las transacciones cerradas.

Los cambios de catálogo y estrenos marcan la instantánea para reconstruirla bajo demanda con un intervalo mínimo de 30 minutos, y un fallo conserva la última instantánea disponible con retroceso de 30 segundos. La selección está limitada a 100 resultados por consulta, desde un conjunto acotado y ordenado por popularidad y valoración pública. Las pantallas de inicio, seguimiento y recomendaciones solicitan el cálculo cuando se visitan. El motor carece de sondeos programados y de migraciones propias. Esto permite a Neon suspenderse cuando no hay tráfico ni otros trabajos activos. Con varias réplicas, será necesario compartir las invalidaciones y la caché para evitar cálculos duplicados y mantener la frescura de los perfiles.

## Persistencia y migraciones

Flyway ejecuta los scripts de `src/main/resources/db/migration`. Toda modificación del modelo persistente debe incluir una migración SQL reproducible.

El valor actual por defecto es `spring.jpa.hibernate.ddl-auto=update`. Antes de usar `validate` sobre una base vacía es necesario completar una migración base; las migraciones presentes son incrementales y parten del esquema histórico. No cambies este comportamiento en producción sin resolver primero esa línea base.

Los scripts operativos de `ops` incluyen backup, restauración y una propuesta de permisos mínimos para PostgreSQL.

## Seguridad

- JWT Bearer y BCrypt; no se usan sesiones de servidor.
- CORS explícito y configurable.
- Registro público limitado al rol `USER`.
- Recursos privados filtrados por propietario en servicios y repositorios.
- Límites de peticiones distintos para autenticación y tráfico general.
- Errores JSON con `X-Request-Id`, sin cuerpos, tokens ni detalles internos en logs.
- Salud pública sin detalles; métricas de Prometheus restringidas a administración.
- Los tokens de recuperación se almacenan como hash, caducan y son de un solo uso.

El rate limit es local al proceso. Para ejecutar varias réplicas debe sustituirse por un contador compartido.

## Pruebas y build

Ejecuta la suite:

```powershell
./mvnw.cmd test
```

Genera el artefacto:

```powershell
./mvnw.cmd package
```

Las pruebas cubren servicios, contratos HTTP, seguridad, DTOs e integraciones. Al añadir funcionalidad, incluye caminos felices, validación, errores, autorización y aislamiento entre propietarios.

## Imagen Docker

La imagen usa una compilación multi-stage con Eclipse Temurin 21:

```powershell
docker build -t yomio-api .
```

El contenedor escucha en el puerto `8080` y necesita recibir las variables de base de datos, JWT y CORS. En el entorno completo, `docker-compose.yml` las configura y espera a que PostgreSQL esté saludable.

## Criterios para cambios

- Conserva el flujo `controller → service → repository`.
- Usa DTOs y Bean Validation en los límites.
- No aceptes el tenant o propietario desde el cliente.
- Evita consultas privadas por ID sin filtro de usuario y evita N+1.
- Mantén `open-in-view=false`.
- Aísla integraciones externas y no expongas sus respuestas como contrato interno.
- Documenta cambios incompatibles, configuración nueva y migraciones.

Consulta también el [README principal](../../README.md).
