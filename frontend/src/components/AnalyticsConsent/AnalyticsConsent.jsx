import { useSyncExternalStore } from "react";
import { Link, useLocation } from "react-router-dom";
import { setAnalyticsConsent, analyticsConsentStatus, subscribeToAnalyticsConsent } from "../../services/analytics";
import "./AnalyticsConsent.css";

export function AnalyticsConsent() {
  const { pathname } = useLocation();
  const status = useSyncExternalStore(subscribeToAnalyticsConsent, analyticsConsentStatus);

  if (/^\/reset-password\/?$/i.test(pathname) || status !== "pending") return null;

  return (
    <aside className="analytics-consent" aria-labelledby="analytics-consent-title">
      <div>
        <strong id="analytics-consent-title">Analítica opcional</strong>
        <p>Google Analytics puede ayudarnos a entender qué recorridos funcionan. No enviamos usuario, email, búsquedas ni contenido privado.</p>
        <Link to="/privacy">Leer la política de privacidad</Link>
      </div>
      <div className="analytics-consent-actions">
        <button type="button" className="ghost" onClick={() => setAnalyticsConsent(false)}>Rechazar</button>
        <button type="button" className="ghost" onClick={() => setAnalyticsConsent(true)}>Permitir analítica</button>
      </div>
    </aside>
  );
}
