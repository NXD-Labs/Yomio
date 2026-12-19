# Yomio

Yomio es una aplicación web para llevar el seguimiento de anime, películas, manga y manhwa desde un único lugar. Permite consultar un catálogo, registrar progreso, organizar pendientes, valorar capítulos, guardar notas privadas y descubrir recomendaciones basadas en las preferencias del usuario.

## Estado del proyecto

El repositorio contiene una SPA en React y una API REST en Spring Boot que pueden ejecutarse juntas con Docker Compose. El frontend de producción se publica en [yomio.nxdlabs.dev](https://yomio.nxdlabs.dev/) mediante GitHub Pages. La configuración de producción del repositorio apunta a la API de NXDLabs en el VPS de OVHcloud, con PostgreSQL en Neon.

## Funcionalidades

- Registro, inicio de sesión y renovación de sesión mediante JWT Bearer.
- Seguimiento de progreso y lista de pendientes.
- Catálogos de anime, películas, manga y manhwa.
- Calendario de próximas publicaciones con fecha confirmada.
- Notas privadas, valoraciones por capítulo y tendencias agregadas.
- Comunidad con control de spoilers según el progreso del usuario.
- Recomendaciones configurables basadas en reglas.
- Administración de la actualización del catálogo.
- Recuperación de contraseña y eliminación de cuenta.
- Interfaz en español e inglés, páginas legales y consentimiento de analítica.

## Stack

| Área | Tecnología |
| --- | --- |
| API | Java 21, Spring Boot 4.1, Spring MVC, Spring Security, Spring Data JPA |
| Datos | PostgreSQL 16, Hibernate, Flyway |
| Web | React 19, React Router 7, Vite 7, GSAP, i18next |
| Infraestructura | Docker Compose, Nginx 1.27 |
| Observabilidad | Spring Boot Actuator, Micrometer, Prometheus |

## Inicio rápido con Docker

Requisitos:

- Docker con Docker Compose.
- Puertos `5173` y `55432` libres.

1. Crea la configuración local:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Sustituye en `.env` `POSTGRES_PASSWORD` y `JWT_SECRET` por valores aleatorios. El secreto JWT debe tener al menos 32 bytes. Para desarrollo local, ajusta también:

   ```dotenv
   CORS_ALLOWED_ORIGINS=http://localhost:5173
   PASSWORD_RESET_BASE_URL=http://localhost:5173/reset-password
   ```

3. Construye y arranca los servicios:

   ```powershell
   docker compose up --build
   ```

4. Abre [http://localhost:5173](http://localhost:5173). La API queda accesible a través del proxy de Nginx y PostgreSQL se publica en `localhost:55432`.

Para detener los contenedores sin borrar los datos:

```powershell
docker compose down
```

El volumen `postgres-data` conserva la base de datos. No uses `docker compose down -v` salvo que quieras eliminarla deliberadamente.

## Desarrollo local

Puedes ejecutar únicamente PostgreSQL en Docker y levantar las dos aplicaciones con recarga en caliente:

```powershell
docker compose up -d postgres
```

Configura en el `.env` raíz las credenciales que usará Spring Boot:

```dotenv
DB_URL=jdbc:postgresql://localhost:55432/tracker
DB_USERNAME=yomio
DB_PASSWORD=el-mismo-valor-de-POSTGRES_PASSWORD
JWT_SECRET=un-secreto-aleatorio-de-al-menos-32-bytes
CORS_ALLOWED_ORIGINS=http://localhost:5173
```

Arranca el backend desde la raíz:

```powershell
./mvnw.cmd spring-boot:run
```

En otra terminal, arranca el frontend:

```powershell
Set-Location frontend
npm install
npm run dev
```

En este modo la web se sirve en `http://localhost:5173` y la API en `http://localhost:8080`. Encontrarás instrucciones más detalladas en las guías de cada parte.

## Verificación

Backend:

```powershell
./mvnw.cmd test
```

Frontend (actualmente no hay una suite automatizada declarada):

```powershell
Set-Location frontend
npm run build
```

## Estructura

```text
.
├── src/                         # API Spring Boot y pruebas Java
├── frontend/                    # SPA React y configuración Nginx
├── docs/                        # Documentación técnica y de publicación
├── ops/                         # Backup, restauración y permisos PostgreSQL
├── docker-compose.yml           # PostgreSQL, API y frontend
├── Dockerfile                   # Imagen de la API
└── pom.xml                      # Dependencias y build Maven
```

## Documentación

- [Backend](docs/backend/README.md): arquitectura, API, configuración, seguridad y migraciones.
- [Frontend](frontend/README.md): rutas, estructura, variables y comandos.
- [Despliegue en GitHub Pages](frontend/README.md#github-pages): validación, publicación y rollback del origen de la API.
- [Contrato de experiencia](UX-CONTRACT.md) y [dirección visual](DESIGN.md).

## Seguridad y producción

- Los recursos privados siempre se filtran por el usuario autenticado; el cliente nunca elige el propietario.
- El registro público crea únicamente usuarios con rol `USER`; las actualizaciones de catálogo requieren `ADMIN`.
- No confirmes secretos ni archivos `.env` en Git.
- CORS debe limitarse a los orígenes reales del despliegue.
- El rate limit actual vive en memoria y no sustituye una solución compartida cuando haya varias réplicas.
- Las migraciones existentes no forman todavía una línea base completa para una base vacía con `ddl-auto=validate`; revisa la guía de preparación antes de producción.

## Flujo de contribución

Mantén los cambios pequeños, acompaña cualquier modificación de esquema con una migración reproducible y valida autorización y aislamiento entre usuarios. Los mensajes de commit siguen [Conventional Commits](https://www.conventionalcommits.org/), por ejemplo `feat: add release reminders` o `fix: scope notes by owner`.

## Licencia

El código y la documentación técnica propios de Yomio se distribuyen bajo la [licencia MIT](LICENSE). Puedes reutilizarlos y redistribuirlos, incluso comercialmente, conservando el aviso de copyright y el texto de la licencia en las copias o partes sustanciales.

El nombre y los logotipos de Yomio, sus ilustraciones y demás recursos gráficos de marca quedan fuera de esta licencia. Para redistribuir una variante con identidad propia, sustituye estos recursos. Las dependencias, fuentes, portadas, imágenes y metadatos de terceros se rigen por sus propias licencias o condiciones.


### Calendario de publicaciones y fichas en español

- El calendario personal consulta los episodios fechados en AniList para las obras seguidas y muestra las fechas en la zona horaria del dispositivo.
- El calendario de manga y manhwa consulta automáticamente los enlaces editoriales de AniList, las fechas originales y los anuncios de apertura gratuita de NAVER WEBTOON, los episodios fechados de WEBTOON internacional, los anuncios de MANGA Plus y las publicaciones identificadas por grupos editoriales oficiales de MangaUpdates. Los enlaces editoriales directos tienen preferencia y cada fecha conserva su atribución. Los avisos editoriales de acceso gratuito se muestran con fecha coreana y hora sin confirmar. No se estiman fechas futuras a partir de la cadencia histórica. V12 conserva el registro editorial manual como respaldo, sin necesidad de intervención para las fuentes automáticas.
- Las sinopsis en español usan las disponibles en MangaDex y, en su defecto, LibreTranslate 1.11.0 con modelos de inglés, español, japonés y coreano. `docker compose up -d translator` prepara el volumen y arranca el servicio; Compose conecta la API a `http://translator:5000/translate` automáticamente. El backend ejecutado fuera de Docker usa `http://localhost:5000/translate`. Para un despliegue independiente de la API, configura `TRANSLATION_URL` con la URL privada del traductor y `TRANSLATION_API_KEY` únicamente si el proveedor lo exige. Si falla la traducción, se conserva la sinopsis original.
