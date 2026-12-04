# Frontend de Yomio

SPA de Yomio construida con React 19, React Router 7 y Vite 7. Consume la API REST, mantiene la sesión JWT en el navegador y ofrece las vistas públicas, privadas y de administración del producto.

## Requisitos

- Node.js 22.
- npm, usando el `package-lock.json` versionado.
- Backend disponible en `http://localhost:8080` durante el desarrollo local.

## Desarrollo

Desde `frontend`:

```powershell
npm install
npm run dev
```

La aplicación queda disponible en [http://localhost:5173](http://localhost:5173). Por defecto, Vite redirige `/api` y `/actuator/health` a `http://localhost:8080`. Para conectarte directamente a otro backend durante el desarrollo, define `VITE_API_URL` en `frontend/.env.development.local`.

## Comandos

| Comando | Descripción |
| --- | --- |
| `npm run dev` | Servidor Vite con recarga en caliente en el puerto `5173` |
| `npm run build` | Build de producción en `dist` |
| `npm run preview` | Previsualiza localmente el build generado |

Actualmente no hay scripts de test, lint o formateo declarados en `package.json`. No los des por ejecutados ni por disponibles hasta incorporarlos al proyecto.

## Variables de entorno

Copia el ejemplo sin confirmar el resultado en Git:

```powershell
Copy-Item .env.example .env
```

| Variable | Uso |
| --- | --- |
| `VITE_API_URL` | Origen HTTP(S) de la API, sin ruta ni `/api`. En producción se lee de `.env.production`. Vacío usa el mismo origen y los proxies de Vite o Nginx. |
| `VITE_BASE_PATH` | Prefijo público de la SPA. GitHub Actions lo deriva de Pages. El dominio personalizado y el desarrollo local usan `/`. |
| `VITE_PUBLIC_SITE_URL` | URL canónica pública y metadatos sociales |
| `VITE_LEGAL_ENTITY_NAME` | Titular legal mostrado en las páginas legales |
| `VITE_PRIVACY_EMAIL` | Contacto de privacidad |
| `VITE_LEGAL_ADDRESS` | Dirección legal verificada |
| `VITE_ANALYTICS_ENABLED` | Habilita la integración opcional de analítica |
| `VITE_GA_MEASUREMENT_ID` | Identificador de GA4, si se habilita y existe consentimiento |
| `VITE_LOCAL_BUSINESS_NAME`, `VITE_PUBLIC_ADDRESS`, `VITE_PUBLIC_LOCALITY`, `VITE_PUBLIC_COUNTRY` | Datos públicos opcionales y verificados |
| `VITE_MAPS_DIRECTIONS_URL` | Enlace opcional a indicaciones |

Las variables `VITE_*` quedan incluidas en el bundle durante el build: nunca guardes secretos en ellas. No rellenes identidad legal, ubicación, reseñas o datos de negocio con contenido ficticio.

## Rutas

Públicas:

- `/`: landing para visitantes e inicio personal para usuarios autenticados.
- `/auth`: registro e inicio de sesión.
- `/reset-password`: solicita un enlace de recuperación o acepta el token del enlace para guardar la nueva contraseña.
- `/privacy` y `/legal`: información legal.
- Cualquier ruta desconocida muestra la página 404 de marca.

Privadas:

- `/tracking`, `/wishlist` y `/calendar`.
- `/catalog/anime`, `/catalog/manga`, `/catalog/manhwa` y `/catalog/movie`.
- `/catalog/:type/:id`.
- `/stories/:mediaId` y `/ratings/:mediaId`.
- `/recommendations`.
- `/admin`, disponible solo para el rol `ADMIN`.

La protección del router mejora la experiencia, pero la autorización efectiva siempre corresponde al backend.

## Estructura

```text
src/
├── components/       # Componentes reutilizables y estilos asociados
├── context/          # Sesión y estado de seguimiento
├── content/          # Contenido de marketing
├── layouts/          # Estructura de páginas autenticadas
├── lib/i18n/         # Configuración y recursos de traducción
├── pages/            # Pantallas agrupadas por funcionalidad
├── routes/           # Declaración y protección de rutas
├── services/         # Cliente HTTP y analítica
├── App.jsx
├── main.jsx
└── styles.css
```

Los estilos específicos viven junto a su componente o página. `DESIGN.md` y `UX-CONTRACT.md`, en la raíz, recogen decisiones compartidas de diseño e interacción.

## Sesión y API

El cliente HTTP está centralizado en `src/services/api.js`, añade el header `Authorization: Bearer ...`, impone un timeout y muestra la referencia `X-Request-Id` cuando el backend la devuelve.

La sesión actual se conserva en `localStorage`, sincroniza el cierre entre pestañas y avisa cinco minutos antes de la expiración. Esto mantiene compatibilidad con el contrato vigente, pero implica riesgo residual ante XSS; conserva la CSP, evita HTML sin escapar y no registres tokens ni datos personales.

## Internacionalización, SEO y analítica

- i18next centraliza los textos traducibles en `src/lib/i18n`.
- `SeoManager` gestiona título, descripción, canonical, Open Graph, Twitter, robots y schema por ruta.
- GA4 solo debe cargarse cuando el flag, el identificador y el consentimiento explícito estén presentes.
- Los eventos de conversión no deben contener PII.

## Build y despliegue

Valida el build:

```powershell
npm run build
```

La imagen Docker compila la SPA con Node 22 y fija `VITE_API_URL` vacío para que Nginx 1.27 sirva la web y enrute `/api/` y `/actuator/health` al servicio `api` de Compose. `nginx.conf` incluye el fallback de React Router y las cabeceras de seguridad.

```powershell
docker build -t yomio-frontend .
```

Al desplegar fuera de Compose, conserva el fallback de SPA y configura el proxy o `VITE_API_URL` de forma coherente con CORS.

### GitHub Pages

El frontend se publica en [yomio.nxdlabs.dev](https://yomio.nxdlabs.dev/). El workflow `.github/workflows/deploy-pages.yml` se ejecuta con cada push a `master` y también admite ejecución manual. Lee la URL de Pages para compilar React Router y los recursos con base `/` en el dominio personalizado. Las rutas directas se sirven mediante el `404.html` de respaldo de Pages. La respuesta HTTP conserva el estado 404 y React muestra la ruta solicitada una vez cargado el JavaScript.

El origen de producción es `https://api-yomio.nxdlabs.dev` y se versiona en `frontend/.env.production`. El workflow dejó de leer la variable de repositorio `VITE_API_URL`; si sigue configurada en GitHub, ya no afecta al build.

#### Publicación

1. Verifica que **Settings → Pages** use **GitHub Actions** y el dominio personalizado `yomio.nxdlabs.dev`. Su registro DNS CNAME apunta a `nxd-labs.github.io`. En el backend de NXDLabs confirma que `CORS_ALLOWED_ORIGINS` incluye `https://yomio.nxdlabs.dev` y que `PASSWORD_RESET_BASE_URL` apunta a `https://yomio.nxdlabs.dev/reset-password`. La conexión a Neon, el secreto JWT y las credenciales de Brevo se gestionan solo en el backend.
2. Desde `frontend`, reproduce el build de Pages en PowerShell:

   ```powershell
   npm ci
   $env:VITE_BASE_PATH = '/'
   $env:VITE_PUBLIC_SITE_URL = 'https://yomio.nxdlabs.dev'
   npm run build
   Copy-Item dist/index.html dist/404.html
   New-Item dist/.nojekyll -ItemType File -Force | Out-Null
   ```

   Comprueba en `dist` el origen de NXDLabs, el sitio canónico y las rutas de recursos bajo `/assets/`. Usa el proxy de desarrollo para las pruebas locales y el dominio personalizado como origen para comprobar CORS.
3. Comprueba salud, preflight y catálogo desde el dominio personalizado. Los usuarios que accedían desde `github.io` deben iniciar sesión en el dominio nuevo porque el navegador guarda la sesión por origen. Usa una cuenta de prueba autorizada para validar registro, login, renovación, cierre, recuperación de contraseña, biblioteca, progreso, reseñas y valoraciones. El registro envía un correo de bienvenida si Brevo está configurado. La aplicación carece de activación de cuenta por correo.
4. Tras aprobar la validación, integra el cambio en `master` para activar **Deploy frontend to GitHub Pages**. Comprueba el job de publicación, abre la web y revisa en la pestaña **Network** que las llamadas vayan a NXDLabs. Comprueba también el acceso directo a una ruta de la SPA.

#### Rollback a Render

1. Comprueba que `https://yomio.onrender.com` sigue saludable, autoriza `https://yomio.nxdlabs.dev` y sirve contratos compatibles con los datos actuales. Confirma la compatibilidad de JWT y del enlace de recuperación en el dominio personalizado antes de redirigir tráfico.
2. En un cambio de rollback, modifica solo `VITE_API_URL` en `frontend/.env.production` al origen de Render, compila y comprueba el artefacto. Tras la aprobación, integra el cambio en `master` para republicar Pages.
3. Verifica en el navegador el origen efectivo, el catálogo y el inicio de sesión. Si los secretos JWT difieren, vuelve a iniciar sesión. Para regresar a NXDLabs, revierte el cambio de rollback y publica de nuevo.

## Criterios para cambios

- Reutiliza el cliente API y los contextos existentes.
- Mantén estados de carga, vacío, error, éxito y permisos.
- Comprueba teclado, foco, contraste, movimiento reducido y diseño responsive.
- No uses el estado del frontend como barrera de seguridad.
- Actualiza traducciones, metadatos y documentación al añadir rutas visibles.
- Ejecuta `npm run build` antes de entregar cambios.

Consulta también el [README principal](../README.md) y la [guía del backend](../docs/backend/README.md).
