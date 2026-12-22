import { ExternalLink } from "lucide-react";
import { useSyncExternalStore } from "react";
import { Link } from "react-router-dom";
import { analyticsConsentStatus, setAnalyticsConsent, subscribeToAnalyticsConsent } from "../../services/analytics";
import "./LegalDocumentContent.css";

const owner = import.meta.env.VITE_LEGAL_ENTITY_NAME?.trim() || "[Identidad del titular pendiente]";
const country = import.meta.env.VITE_LEGAL_COUNTRY?.trim();
const privacyEmail = import.meta.env.VITE_PRIVACY_EMAIL?.trim();
const email = import.meta.env.VITE_LEGAL_CONTACT_EMAIL?.trim() || privacyEmail;
const address = import.meta.env.VITE_LEGAL_ADDRESS?.trim();
const taxId = import.meta.env.VITE_LEGAL_TAX_ID;
const registry = import.meta.env.VITE_LEGAL_REGISTRY;
const effectiveDate = import.meta.env.VITE_LEGAL_EFFECTIVE_DATE;
const policyRevision = "2026-12-22";
const licenseUrl = "https://github.com/NXD-Labs/Yomio/blob/master/LICENSE";

function EmailContact({ address }) {
  return address ? <a href={`mailto:${address}`}>{address}</a> : <strong>[Correo de contacto pendiente]</strong>;
}

export function LegalEffectiveDate() {
  return <>Versión {policyRevision}. {effectiveDate && effectiveDate >= policyRevision
    ? <>En vigor desde el <time dateTime={effectiveDate}>{effectiveDate}</time>.</>
    : <>Fecha de entrada en vigor pendiente de confirmación.</>}</>;
}

export function LegalDocumentContent({ document, onSelectDocument }) {
  return (
    <div className="legal-content">
      {document === "privacy" ? <PrivacyContent /> : <LegalContent onSelectDocument={onSelectDocument} />}
    </div>
  );
}

function PrivacyContent() {
  return <>
    <section>
      <h2>1. Responsable</h2>
      <p>El responsable del tratamiento es <strong>{owner}</strong>{country && <>, con establecimiento en {country}</>}. Para cualquier consulta de privacidad, escribe a <EmailContact address={privacyEmail} />.</p>
    </section>
    <section>
      <h2>2. Datos que tratamos y por qué</h2>
      <p><strong>Cuenta y seguimiento.</strong> Usamos tu nombre de usuario, correo electrónico y contraseña protegida mediante un hash para crear y proteger tu cuenta. Para prestarte el servicio que solicitas guardamos tu biblioteca, progreso, valoraciones, notas, pendientes y preferencias. Tus valoraciones y tu actividad de seguimiento pueden influir en las recomendaciones de títulos. Estas funciones se basan en la ejecución de las condiciones del servicio (art. 6.1.b del RGPD). Los datos de alta son necesarios para crear la cuenta. Las notas y la actividad de seguimiento son opcionales.</p>
      <p><strong>Preferencia de contenido adulto.</strong> Por defecto ocultamos las fichas y portadas clasificadas para mayores de 18 años. Si eliges mostrarlas, te pedimos que declares expresamente que eres mayor de edad y guardamos únicamente el estado de la preferencia en tu cuenta para prestar la función que solicitas. La declaración no requiere fecha de nacimiento, documento de identidad, imagen ni datos biométricos, y no acredita objetivamente tu edad. Puedes desactivar la opción en cualquier momento desde Ajustes. Ocultar de nuevo una obra conserva el seguimiento y las notas privadas que hayas guardado. La preferencia no aparece en perfiles públicos, resúmenes administrativos ni eventos de analítica.</p>
      <p><strong>Comunidad y contacto.</strong> Si publicas un comentario, otros usuarios de Yomio pueden ver tu nombre de usuario y el contenido publicado. Si usas Contacto, guardamos el asunto, la categoría y el mensaje vinculados a tu cuenta para atender tu solicitud. Tratamos estos datos para prestar las funciones que solicitas y, según el motivo del contacto, por el interés legítimo de atender consultas y reclamaciones (art. 6.1.b y 6.1.f).</p>
      <p><strong>Seguridad y funcionamiento.</strong> Los registros técnicos pueden incluir datos de red, fecha, resultado e identificador de petición. Los usamos por nuestro interés legítimo en proteger cuentas y el servicio, limitar abusos y diagnosticar errores. Por el mismo fundamento, registramos la fecha y versión de las condiciones para acreditar su aceptación (art. 6.1.f). Cuando sea exigible, tratamos datos para cumplir obligaciones legales (art. 6.1.c).</p>
      <p><strong>Medición de uso.</strong> Si Google Analytics está habilitado, solo se carga con tu consentimiento (art. 6.1.a). Mide visitas y eventos como el inicio de sesión o el uso del seguimiento. Puedes rechazarlo y seguir utilizando Yomio.</p>
    </section>
    <section>
      <h2>3. Proveedores y transferencias</h2>
      <p><strong>Web y API.</strong> GitHub Pages aloja la web y registra la dirección IP de las visitas con fines de seguridad. GitHub indica que puede tratar datos en Estados Unidos y otros países, y describe su adhesión al Marco de Privacidad de Datos UE-EE. UU. y el uso de cláusulas contractuales tipo para las transferencias que correspondan. Cloudflare intermedia las solicitudes a la API y puede tratar la dirección IP y otros datos del tráfico. La API se ejecuta en infraestructura de OVHcloud. <a href="https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement#international-data-transfers">Transferencias de GitHub</a> · <a href="https://www.cloudflare.com/cloudflare-customer-dpa/">Acuerdo de tratamiento de Cloudflare</a></p>
      <p><strong>Base de datos.</strong> Neon aloja la base de producción en la región de AWS de Londres, Reino Unido, fuera del Espacio Económico Europeo. La Comisión Europea reconoce un nivel adecuado de protección para las transferencias al Reino Unido cubiertas por su decisión. <a href="https://eur-lex.europa.eu/eli/dec_impl/2025/2574/oj?locale=es">Decisión de adecuación del Reino Unido</a></p>
      <p><strong>Correo de servicio.</strong> Brevo recibe la dirección de destino y el contenido necesario para enviar correos de bienvenida y recuperación. Brevo informa de que sus bases de datos se alojan en la Unión Europea, en Francia, Alemania y Bélgica. <a href="https://help.brevo.com/hc/en-us/articles/360001005510-Data-storage-location">Ubicación del almacenamiento de Brevo</a></p>
      <p>Yomio consulta fuentes públicas como AniList, Kitsu y MangaDex para obtener metadatos, fechas y portadas. Si tu navegador solicita imágenes desde servidores externos, estos pueden recibir tu dirección IP y datos técnicos de la conexión.</p>
      <p>Si se habilita Google Analytics y aceptas la analítica, Google puede recibir datos de navegación e identificadores de cookies. Puedes escribir al contacto de privacidad para solicitar información sobre otros destinos y obtener una copia de las garantías aplicables a las transferencias.</p>
    </section>
    <section>
      <h2>4. Conservación y seguridad</h2>
      <p><strong>Cuenta, actividad y contacto.</strong> Conservamos los datos de cuenta, seguimiento y aceptación de las condiciones mientras mantengas la cuenta. Los mensajes del formulario Contacto pueden seguir almacenados después de resolverlos y se eliminan de la base en uso al borrar la cuenta.</p>
      <p><strong>Recuperación de contraseña.</strong> El enlace caduca a los 15 minutos y es de un solo uso. Yomio guarda un hash del código de recuperación. Su caducidad impide utilizarlo. El registro del código se elimina de la base en uso cuando solicitas otro enlace o borras la cuenta.</p>
      <p><strong>Historial de restauración y respaldos.</strong> La base de producción tiene una ventana de restauración de seis horas. También mantenemos en Neon una copia separada, tomada antes de una migración, que contiene datos de cuentas y actualmente carece de caducidad automática. El borrado en la base en uso puede dejar datos en el historial o en esa copia. Puedes solicitar información sobre la supresión en respaldos al contacto de privacidad.</p>
      <p><strong>Registros de servicio.</strong> Utilizamos los registros técnicos para la seguridad y el diagnóstico. Los plazos de los registros técnicos y de los correos de servicio dependen de la configuración de los servicios que los generan. Brevo permite configurar el borrado de sus registros de entrega y decidir si guarda vistas previas de los mensajes. <a href="https://help.brevo.com/hc/en-us/articles/4415743225746-Configure-a-custom-retention-period-for-your-transactional-logs-and-email-previews">Conservación de registros y vistas previas en Brevo</a></p>
      <p>Aplicamos controles de acceso a la cuenta y a los datos privados. El acceso a las notas y el seguimiento requiere autenticación y está limitado a la persona titular de la cuenta.</p>
    </section>
    <section id="account-deletion">
      <h2>5. Eliminación de la cuenta</h2>
      <p>Inicia sesión, abre Ajustes desde tu perfil y selecciona «Eliminar mi cuenta». Tras confirmar la eliminación, Yomio borra el perfil y sus datos asociados de la base de datos en uso. Las respuestas de otras personas a comentarios eliminados se conservan de forma independiente. La eliminación de la cuenta es irreversible.</p>
    </section>
    <section id="analytics">
      <h2>6. Almacenamiento del navegador y cookies</h2>
      <p>Yomio usa el almacenamiento local del navegador para mantener tu sesión y la información de perfil necesaria para aplicar tus preferencias de contenido, recordar el idioma y el tema que elijas y guardar tu elección de analítica. También usa el almacenamiento de sesión para mostrar avisos de autenticación. Puedes borrar estos datos desde el navegador. Si borras los de autenticación, tendrás que volver a iniciar sesión.</p>
      <p>Si habilitas Google Analytics, Google puede usar las cookies <code>_ga</code> y <code>_ga_*</code> para distinguir navegadores y mantener el estado de sesión. Su duración predeterminada es de dos años. Puedes borrar las cookies desde los ajustes del navegador. La configuración de Yomio deniega el almacenamiento y la personalización publicitarios. Las visitas y eventos enviados expresamente por Yomio omiten los identificadores de obras en las rutas de fichas, notas y valoraciones.</p>
      <AnalyticsPreferences />
    </section>
    <section>
      <h2>7. Tus derechos</h2>
      <p>Puedes solicitar acceso, rectificación, supresión, limitación del tratamiento, oposición y portabilidad cuando procedan. Para ejercerlos, escribe a <EmailContact address={privacyEmail} />. También puedes retirar el consentimiento de analítica desde esta página. La retirada afecta al tratamiento futuro.</p>
      <p>Puedes presentar una reclamación ante tu autoridad de protección de datos. En España, puedes dirigirte a la <a href="https://www.aepd.es/derechos-y-deberes/ejerce-tus-derechos">Agencia Española de Protección de Datos</a>.</p>
    </section>
    <section>
      <h2>8. Menores y cambios en esta política</h2>
      <p>El uso por menores queda sujeto a los requisitos de edad y autorización de la legislación aplicable. Las personas menores de 18 años deben mantener oculto el contenido exclusivo para adultos. Si el tratamiento de los datos de una persona menor depende de su consentimiento, en España se requiere la intervención de quien ejerza la patria potestad o tutela cuando así lo exige la ley. Si tienes a tu cargo a un menor y quieres comunicar un contenido inadecuado o consultar el tratamiento de sus datos, escribe al contacto de privacidad.</p>
      <p>Publicaremos las actualizaciones en esta página e informaremos de los cambios relevantes cuando corresponda.</p>
    </section>
  </>;
}

function AnalyticsPreferences() {
  const status = useSyncExternalStore(subscribeToAnalyticsConsent, analyticsConsentStatus);
  if (status === "unavailable") return <p>La analítica opcional está desactivada.</p>;

  return (
    <div className="legal-analytics">
      <p role="status">{status === "granted" ? "Analítica permitida." : status === "denied" ? "Analítica rechazada." : "Puedes elegir si permites la analítica."}</p>
      <button type="button" className="ghost" onClick={() => setAnalyticsConsent(false)} disabled={status === "denied"}>Rechazar analítica</button>
      <button type="button" className="ghost" onClick={() => setAnalyticsConsent(true)} disabled={status === "granted"}>Permitir analítica</button>
    </div>
  );
}

function LegalContent({ onSelectDocument }) {
  return <>
    <section>
      <h2>1. Titular del servicio</h2>
      <p>
        Titular <strong>{owner}</strong><br />
        {country && <>País de establecimiento {country}<br /></>}
        {address && <>Dirección del titular {address}<br /></>}
        Contacto <EmailContact address={email} />
        {taxId && <><br />Identificación fiscal {taxId}</>}
        {registry && <><br />Datos registrales {registry}</>}
      </p>
    </section>
    <section>
      <h2>2. Objeto y condiciones de uso</h2>
      <p>Yomio permite organizar el seguimiento de anime, películas, manga y manhwa. Para usar las funciones de cuenta debes aceptar estas condiciones, aportar datos exactos, proteger tus credenciales y respetar los derechos de otras personas. Quedan prohibidos la suplantación, el acoso, la publicación de contenido ilícito y el abuso que afecte al servicio o a su API.</p>
      <p>Si publicas contenido, conservas los derechos que te correspondan y autorizas a Yomio a alojarlo y mostrarlo a otros usuarios para prestar las funciones comunitarias. Puedes comunicar contenido ilícito o infracciones de derechos escribiendo al contacto del titular e indicando cómo localizar el contenido. Yomio podrá retirar contenido infractor o restringir una cuenta cuando sea necesario para proteger a otras personas o al servicio. Puedes usar el mismo contacto para pedir una revisión de la medida.</p>
    </section>
    <section>
      <h2>3. Contenido reservado a personas adultas</h2>
      <p>Algunas obras del catálogo, incluidas las clasificadas como hentai, pueden contener referencias, descripciones o portadas de carácter sexual explícito y son exclusivamente para personas de 18 años o más. Yomio oculta por defecto las obras identificadas como adultas y las fichas pendientes de clasificación. El servicio ofrece información de seguimiento y metadatos de obras de terceros.</p>
      <p>Las personas adultas pueden activar en Ajustes del perfil la opción «Dejar de ocultar contenido apto solo para adultos», previa declaración expresa de que tienen 18 años o más. Las personas menores de edad no deben activar esta opción ni proporcionar declaraciones falsas. El ajuste puede desactivarse en cualquier momento y no elimina los datos de seguimiento existentes.</p>
      <p>La declaración de mayoría de edad es una medida de control de visibilidad y no constituye una comprobación objetiva de la edad. La clasificación puede estar incompleta o contener errores. Si detectas contenido reservado a personas adultas que aparece cuando la opción está desactivada, comunícalo al titular mediante Contacto o el correo indicado en este aviso. Las propuestas comunitarias deben declarar correctamente su clasificación y evitar la difusión de material ilícito o contenido sexual explícito en comentarios.</p>
    </section>
    <section>
      <h2>4. Código, marca y contenidos de terceros</h2>
      <p>El código y la documentación técnica propios de Yomio se publican bajo la <a href={licenseUrl}>licencia MIT</a>. La licencia permite la reutilización, incluida la comercial, con conservación de los avisos exigidos. El nombre, los logotipos y recursos gráficos de marca se reservan a sus titulares. Las dependencias, fuentes y los títulos, portadas y metadatos de terceros se rigen por sus propias licencias o condiciones.</p>
    </section>
    <section>
      <h2>5. Disponibilidad y enlaces</h2>
      <p>El servicio puede cambiar o interrumpirse temporalmente por mantenimiento o incidencias. Las fichas y fechas procedentes de terceros pueden variar o contener errores. Los sitios externos se rigen por sus propias condiciones.</p>
      <p>Puedes dejar de usar Yomio y eliminar tu cuenta desde Ajustes. Publicaremos aquí los cambios de estas condiciones e informaremos de las modificaciones relevantes cuando corresponda.</p>
    </section>
    <section>
      <h2>6. Legislación y reclamaciones</h2>
      <p>Puedes plantear consultas o reclamaciones al contacto del titular. Se aplicarán la legislación y los tribunales competentes que correspondan, con respeto a los derechos imperativos de las personas consumidoras.</p>
    </section>
    {onSelectDocument ? (
      <button className="legal-source" type="button" onClick={() => onSelectDocument("privacy")}><ExternalLink size={16} aria-hidden="true" /> Consultar política de privacidad</button>
    ) : (
      <Link className="legal-source" to="/privacy"><ExternalLink size={16} aria-hidden="true" /> Consultar política de privacidad</Link>
    )}
  </>;
}
