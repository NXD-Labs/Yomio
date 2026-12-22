const ALLOWED_EVENTS = new Set([
  "onboarding_started",
  "account_created",
  "onboarding_completed",
  "login_completed",
  "title_added",
  "progress_updated",
  "frontend_crash"
]);

const CONSENT_KEY = "yomio_analytics_consent";
const CONSENT_CHANGE_EVENT = "yomio:analytics-consent";
const measurementId = import.meta.env.VITE_GA_MEASUREMENT_ID?.trim();
const analyticsEnabled = import.meta.env.VITE_ANALYTICS_ENABLED === "true";
let googleTagLoaded = false;

function prepareGoogleTag() {
  window.dataLayer = window.dataLayer || [];
  window.gtag = window.gtag || function gtag() { window.dataLayer.push(arguments); };
}

function loadGoogleTag() {
  if (!analyticsIsConfigured() || googleTagLoaded || document.querySelector("script[data-yomio-ga]")) return;
  prepareGoogleTag();
  window.gtag("consent", "update", {
    analytics_storage: "granted",
    ad_storage: "denied",
    ad_user_data: "denied",
    ad_personalization: "denied"
  });
  window.gtag("js", new Date());
  window.gtag("config", measurementId, {
    send_page_view: false,
    allow_google_signals: false,
    allow_ad_personalization_signals: false
  });
  const script = document.createElement("script");
  script.async = true;
  script.dataset.yomioGa = "true";
  script.src = `https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(measurementId)}`;
  document.head.appendChild(script);
  googleTagLoaded = true;
}

export function analyticsIsConfigured() {
  return analyticsEnabled && Boolean(measurementId) && !/\/reset-password\/?$/i.test(window.location.pathname);
}

export function analyticsConsentStatus() {
  if (!analyticsIsConfigured()) return "unavailable";
  return localStorage.getItem(CONSENT_KEY) || "pending";
}

export function subscribeToAnalyticsConsent(onChange) {
  function onStorage(event) {
    if (event.key !== CONSENT_KEY && event.key !== null) return;
    if (measurementId) window[`ga-disable-${measurementId}`] = analyticsConsentStatus() !== "granted";
    onChange();
  }

  window.addEventListener(CONSENT_CHANGE_EVENT, onChange);
  window.addEventListener("storage", onStorage);
  return () => {
    window.removeEventListener(CONSENT_CHANGE_EVENT, onChange);
    window.removeEventListener("storage", onStorage);
  };
}

export function initializeAnalytics() {
  if (!analyticsIsConfigured()) return;
  prepareGoogleTag();
  window.gtag("consent", "default", {
    analytics_storage: "denied",
    ad_storage: "denied",
    ad_user_data: "denied",
    ad_personalization: "denied",
    wait_for_update: 500
  });
  if (analyticsConsentStatus() === "granted") loadGoogleTag();
}

export function setAnalyticsConsent(granted) {
  if (!analyticsIsConfigured()) return;
  const value = granted ? "granted" : "denied";
  localStorage.setItem(CONSENT_KEY, value);
  window[`ga-disable-${measurementId}`] = !granted;
  if (granted) {
    loadGoogleTag();
    trackPageView(window.location.pathname, document.title);
  }
  window.dispatchEvent(new Event(CONSENT_CHANGE_EVENT));
}

function safeAnalyticsPath(path) {
  return path.replace(/^(\/catalog\/(?:anime|manga|manhwa|movie))\/[^/]+\/?$/i, "$1/detail")
    .replace(/^(\/(?:stories|ratings))\/[^/]+\/?$/i, "$1/detail");
}

export function trackPageView(path, title) {
  const granted = analyticsConsentStatus() === "granted";
  if (measurementId) window[`ga-disable-${measurementId}`] = !granted;
  if (!granted) return;
  loadGoogleTag();
  const safePath = safeAnalyticsPath(path);
  window.gtag?.("event", "page_view", {
    page_path: safePath,
    page_title: safePath === path ? title : "Detalle de título | Yomio",
    page_location: new URL(safePath, window.location.origin).href,
    page_referrer: ""
  });
}

export function trackEvent(name) {
  if (!ALLOWED_EVENTS.has(name)) return;
  const event = { event: name };
  window.dispatchEvent(new CustomEvent("yomio:analytics", { detail: event }));
  if (analyticsConsentStatus() === "granted") {
    const path = window.location.pathname;
    const safePath = safeAnalyticsPath(path);
    window.gtag?.("event", name, {
      page_path: safePath,
      page_location: new URL(safePath, window.location.origin).href,
      page_title: safePath === path ? document.title : "Detalle de título | Yomio",
      page_referrer: ""
    });
  }
}
