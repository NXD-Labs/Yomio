import { useGSAP } from "@gsap/react";
import { gsap } from "gsap";
import { Bookmark, BookOpen, CalendarDays, ChevronDown, ClipboardList, Film, FilePlus2, Home, Languages, Library, LogOut, Mail, Menu, MonitorPlay, Moon, PanelLeftClose, PanelLeftOpen, RefreshCw, Scale, Settings, Shield, ShieldCheck, Sparkles, Sun, UserRound } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NavLink, Outlet, useLocation } from "react-router-dom";
import { TrackingEditorModal } from "../components/TrackingEditorModal/TrackingEditorModal";
import { AccountSettingsModal } from "../components/AccountSettingsModal/AccountSettingsModal";
import { LegalDocumentsModal } from "../components/LegalDocumentsModal/LegalDocumentsModal";
import { TrackerProvider, useTracker } from "../context/TrackerContext";
import { useAuth } from "../context/AuthContext";
import { apiRequest } from "../services/api";
import { publicPath } from "../lib/publicPath";

gsap.registerPlugin(useGSAP);

const titlesByPath = {
  "/": "layout.titles.home",
  "/tracking": "layout.titles.tracking",
  "/calendar": "layout.titles.calendar",
  "/wishlist": "layout.titles.wishlist",
  "/catalog/anime": "layout.titles.animeCatalog",
  "/catalog/manga": "layout.titles.mangaCatalog",
  "/catalog/manhwa": "layout.titles.manhwaCatalog",
  "/catalog/movie": "layout.titles.movieCatalog",
  "/catalog/submit": "submissions.title",
  "/recommendations": "layout.titles.recommendations",
  "/admin": "layout.titles.admin",
  "/contact": "layout.titles.contact"
};

const THEME_STORAGE_KEY = "daytracker_theme";
const MOBILE_NAVIGATION = "(max-width: 1040px)";

function getInitialTheme() {
  try {
    const storedTheme = localStorage.getItem(THEME_STORAGE_KEY);
    if (storedTheme === "light" || storedTheme === "dark") {
      return storedTheme;
    }
  } catch {
    // The system preference remains a safe fallback when storage is unavailable.
  }
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

export function AppLayout({ children }) {
  const { user } = useAuth();
  // Recreate private views and requests whenever content visibility changes.
  return (
    <TrackerProvider key={`${user?.id ?? "anonymous"}:${Boolean(user?.showAdultContent)}`}>
      <AppShell>{children}</AppShell>
    </TrackerProvider>
  );
}

function AppShell({ children }) {
  const { t, i18n } = useTranslation();
  const { user, token, isAdmin, logout } = useAuth();
  const { loadItems, catalogSubmissionRevision } = useTracker();
  const [pendingSubmissions, setPendingSubmissions] = useState(0);
  const location = useLocation();
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [mobileNavigation, setMobileNavigation] = useState(() => window.matchMedia(MOBILE_NAVIGATION).matches);
  const [profileOpen, setProfileOpen] = useState(false);
  const [logoutStep, setLogoutStep] = useState(0);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [theme, setTheme] = useState(getInitialTheme);
  const [legalDocument, setLegalDocument] = useState(null);
  const profileMenuRef = useRef(null);
  const sidebarRef = useRef(null);
  const sidebarToggleRef = useRef(null);
  const layoutRef = useRef(null);
  const themeToggleRef = useRef(null);
  const themeWashRef = useRef(null);
  const themeTimelineRef = useRef(null);
  const reducedMotionRef = useRef(false);
  const pages = [
    { to: "/", label: t("layout.nav.home"), icon: Home, end: true },
    { to: "/tracking", label: t("layout.nav.tracking"), icon: ClipboardList },
    { to: "/calendar", label: t("layout.nav.calendar"), icon: CalendarDays },
    { to: "/wishlist", label: t("layout.nav.wishlist"), icon: Bookmark },
    { to: "/catalog/anime", label: t("layout.nav.animeCatalog"), icon: MonitorPlay },
    { to: "/catalog/manga", label: t("layout.nav.mangaCatalog"), icon: Library },
    { to: "/catalog/manhwa", label: t("layout.nav.manhwaCatalog"), icon: BookOpen },
    { to: "/catalog/movie", label: t("layout.nav.movieCatalog"), icon: Film },
    { to: "/catalog/submit", label: t("submissions.nav"), icon: FilePlus2 },
    { to: "/recommendations", label: t("layout.nav.recommendations"), icon: Sparkles },
    { to: "/contact", label: t("layout.nav.contact"), icon: Mail, className: "contact-link" }
  ];
  const detailType = location.pathname.split("/")[2];
  const contextualTitle = location.pathname.startsWith("/ratings/")
    ? "layout.titles.chapterRatings"
    : location.pathname.startsWith("/stories/")
      ? "layout.titles.storyWorkspace"
      : detailType ? `layout.titles.${detailType}Catalog` : null;
  const pageTitle = t(titlesByPath[location.pathname] || contextualTitle || "layout.titles.home");

  useEffect(() => {
    if (!isAdmin || !token) {
      setPendingSubmissions(0);
      return;
    }
    const controller = new AbortController();
    apiRequest("/api/admin/catalog-submissions/count", { signal: controller.signal }, token)
      .then(data => { if (!controller.signal.aborted) setPendingSubmissions(data.pending); })
      .catch(() => {});
    return () => controller.abort();
  }, [isAdmin, token, catalogSubmissionRevision, location.pathname]);

  useEffect(() => {
    setMobileMenuOpen(false);
    setProfileOpen(false);
    setLogoutStep(0);
  }, [location.pathname]);

  useEffect(() => {
    const query = window.matchMedia(MOBILE_NAVIGATION);
    function updateNavigation() {
      setMobileNavigation(query.matches);
      if (!query.matches) setMobileMenuOpen(false);
    }
    query.addEventListener("change", updateNavigation);
    return () => query.removeEventListener("change", updateNavigation);
  }, []);

  useEffect(() => {
    if (!mobileMenuOpen) return undefined;
    const sidebar = sidebarRef.current;
    const navigation = sidebar.querySelector(".page-nav");
    const target = navigation.querySelector('[aria-current="page"]') ?? navigation.querySelector("a");
    function focusNavigation() {
      if (document.activeElement === sidebarToggleRef.current || document.activeElement === document.body) target?.focus();
    }
    sidebar.addEventListener("transitionend", focusNavigation, { once: true });
    const timer = window.setTimeout(focusNavigation, 220);
    return () => {
      sidebar.removeEventListener("transitionend", focusNavigation);
      window.clearTimeout(timer);
    };
  }, [mobileMenuOpen]);

  useEffect(() => {
    document.documentElement.dataset.appTheme = theme;
    return () => {
      delete document.documentElement.dataset.appTheme;
    };
  }, [theme]);

  useEffect(() => {
    function closeMenus(event) {
      if (event.key === "Escape") {
        if (layoutRef.current?.classList.contains("sidebar-mobile-open")) sidebarToggleRef.current?.focus();
        setMobileMenuOpen(false);
        setProfileOpen(false);
        setLogoutStep(0);
      }
    }
    function closeProfile(event) {
      if (profileMenuRef.current && !profileMenuRef.current.contains(event.target)) {
        setProfileOpen(false);
        setLogoutStep(0);
      }
    }
    document.addEventListener("keydown", closeMenus);
    document.addEventListener("pointerdown", closeProfile);
    return () => {
      document.removeEventListener("keydown", closeMenus);
      document.removeEventListener("pointerdown", closeProfile);
    };
  }, []);

  const { contextSafe } = useGSAP(() => {
    gsap.set(themeWashRef.current, { autoAlpha: 0 });
    const media = gsap.matchMedia();
    media.add("(prefers-reduced-motion: reduce)", () => {
      reducedMotionRef.current = true;
      return () => { reducedMotionRef.current = false; };
    });
    media.add("(prefers-reduced-motion: no-preference)", () => {
      reducedMotionRef.current = false;
    });
    return () => {
      themeTimelineRef.current?.kill();
      media.revert();
    };
  }, { scope: layoutRef });

  function changeLanguage(language) {
    try {
      localStorage.setItem("daytracker_language", language);
    } catch {
      // The active session can still change language when storage is unavailable.
    }
    i18n.changeLanguage(language);
  }

  function applyTheme(nextTheme) {
    try {
      localStorage.setItem(THEME_STORAGE_KEY, nextTheme);
    } catch {
      // Theme still changes for the active session when storage is unavailable.
    }
    setTheme(nextTheme);
  }

  const toggleTheme = contextSafe(() => {
    if (themeTimelineRef.current?.isActive()) return;
    const nextTheme = theme === "dark" ? "light" : "dark";
    const wash = themeWashRef.current;
    const toggle = themeToggleRef.current;
    wash.dataset.targetTheme = nextTheme;

    if (reducedMotionRef.current) {
      applyTheme(nextTheme);
      return;
    }

    themeTimelineRef.current = gsap.timeline({ defaults: { overwrite: "auto" } })
      .to(wash, { autoAlpha: 1, duration: .14, ease: "power1.out" })
      .to(toggle, { scale: .92, rotation: nextTheme === "dark" ? 8 : -8, duration: .14, ease: "power1.in" }, 0)
      // Swap palettes only while the opaque veil fully covers the application.
      .call(() => applyTheme(nextTheme))
      .to(wash, { autoAlpha: 0, duration: .2, ease: "power2.out" })
      .to(toggle, { scale: 1, rotation: 0, duration: .2, ease: "power2.out", clearProps: "transform" }, "<");
  });

  function toggleSidebar() {
    if (mobileNavigation) {
      setMobileMenuOpen((open) => !open);
      return;
    }
    setSidebarCollapsed((collapsed) => !collapsed);
  }

  const sidebarLabel = mobileNavigation
    ? t(mobileMenuOpen ? "layout.closeMenu" : "layout.openMenu")
    : t(sidebarCollapsed ? "layout.expandMenu" : "layout.collapseMenu");

  return (
    <main ref={layoutRef} className={`app-layout${sidebarCollapsed ? " sidebar-collapsed" : ""}${mobileMenuOpen ? " sidebar-mobile-open" : ""}`} data-theme={theme}>
      <div ref={themeWashRef} className="theme-transition-wash" aria-hidden="true" />
      <button className="sidebar-backdrop" type="button" aria-label={t("layout.closeMenu")} onClick={() => {
        setMobileMenuOpen(false);
        sidebarToggleRef.current?.focus();
      }} />
      <aside ref={sidebarRef} className="sidebar" aria-label={t("layout.pages")}>
        <div className="sidebar-header">
          <div className="brand">
            <img className="brand-mark" src={publicPath("yomio-icono.png")} alt={t("common.appName")} />
            <div className="brand-copy">
              <img className="brand-logo" src={publicPath("yomio-logo-fondo-oscuro.png")} alt={t("common.appName")} />
            </div>
          </div>
        </div>

        <nav className="page-nav" id="main-navigation" aria-label={t("layout.pages")}>
          {pages.map((page) => {
            const Icon = page.icon;
            return (
              <NavLink key={page.to} to={page.to} end={page.end} className={page.className}>
                <Icon size={18} />
                <span className="sidebar-label">{page.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <footer className="sidebar-legal" aria-label={t("layout.legal.information")}>
          <button type="button" onClick={() => setLegalDocument("privacy")} aria-haspopup="dialog" title={t("layout.legal.privacy")}><ShieldCheck size={14} aria-hidden="true" /><span>{t("layout.legal.privacyShort")}</span></button>
          <button type="button" onClick={() => setLegalDocument("legal")} aria-haspopup="dialog" title={t("layout.legal.notice")}><Scale size={14} aria-hidden="true" /><span>{t("layout.legal.noticeShort")}</span></button>
        </footer>

      </aside>

      <section className="app-content">
        <header className="topbar">
          <div className="topbar-heading">
            <button ref={sidebarToggleRef} className="icon-button sidebar-toggle" type="button" onClick={toggleSidebar}
              title={sidebarLabel} aria-label={sidebarLabel}
              aria-expanded={mobileNavigation ? mobileMenuOpen : !sidebarCollapsed}
              aria-controls="main-navigation">
              <Menu className="mobile-menu-icon" size={20} />
              {sidebarCollapsed ? <PanelLeftOpen className="desktop-menu-icon" size={20} /> : <PanelLeftClose className="desktop-menu-icon" size={20} />}
            </button>
            <div>
              <span className="eyebrow">{t("layout.personalPanel")}</span>
              <h1>{pageTitle}</h1>
            </div>
          </div>
          <div className="topbar-actions">
            <button
              ref={themeToggleRef}
              className="icon-button theme-toggle"
              type="button"
              onClick={toggleTheme}
              title={theme === "dark" ? t("layout.useLightTheme") : t("layout.useDarkTheme")}
              aria-label={theme === "dark" ? t("layout.useLightTheme") : t("layout.useDarkTheme")}
              aria-pressed={theme === "dark"}
            >
              {theme === "dark" ? <Sun size={18} aria-hidden="true" /> : <Moon size={18} aria-hidden="true" />}
            </button>
            <button className="icon-button" onClick={loadItems} title={t("common.reload")}>
              <RefreshCw size={18} />
            </button>
            {isAdmin && (
              <NavLink to="/admin" className={({ isActive }) => `admin-topbar-link${isActive ? " active" : ""}`} aria-label={pendingSubmissions > 0 ? t("submissions.adminAlert", { count: pendingSubmissions }) : t("layout.nav.administration")}>
                <Shield size={17} aria-hidden="true" />
                <span>{t("layout.nav.administration")}</span>
                {pendingSubmissions > 0 && <strong className="submission-alert-count" aria-live="polite">{pendingSubmissions}</strong>}
              </NavLink>
            )}
            <div className="profile-menu" ref={profileMenuRef}>
              <button className="profile-trigger" type="button" onClick={() => {
                setProfileOpen((open) => !open);
                setLogoutStep(0);
              }} aria-expanded={profileOpen} aria-haspopup="menu" aria-label={t("layout.profileMenu")}>
                <span className="profile-avatar" aria-hidden="true">{user.username?.charAt(0).toUpperCase() || <UserRound size={18} />}</span>
                <span className="profile-trigger-copy">
                  <strong>{user.username}</strong>
                  <small>{user.role}</small>
                </span>
                <ChevronDown size={16} />
              </button>

              {profileOpen && (
                <div className="profile-dropdown" role="menu">
                  <section className="profile-summary">
                    <span className="profile-avatar large" aria-hidden="true">{user.username?.charAt(0).toUpperCase() || <UserRound size={20} />}</span>
                    <div>
                      <strong>{user.username}</strong>
                      <span>{user.email}</span>
                      <small>{user.role}</small>
                    </div>
                  </section>

                  <section className="profile-settings" aria-label={t("layout.settings")}>
                    <button className="profile-settings-button" type="button" onClick={() => {
                      setProfileOpen(false);
                      setSettingsOpen(true);
                    }}><Settings size={16} /> {t("layout.settings")}</button>
                    <div className="profile-language-row">
                      <span><Languages size={16} /> {t("layout.language")}</span>
                      <div className="profile-language-actions">
                        <button type="button" className={i18n.language === "es" ? "active" : ""} onClick={() => changeLanguage("es")}>{t("layout.spanish")}</button>
                        <button type="button" className={i18n.language === "en" ? "active" : ""} onClick={() => changeLanguage("en")}>{t("layout.english")}</button>
                      </div>
                    </div>
                  </section>

                  {logoutStep === 0 && (
                    <button className="profile-logout" type="button" role="menuitem" onClick={() => setLogoutStep(1)}>
                      <LogOut size={17} /> {t("common.logout")}
                    </button>
                  )}
                  {logoutStep > 0 && (
                    <section className="logout-confirmation" aria-live="polite">
                      <strong>{logoutStep === 1 ? t("layout.logoutFirstTitle") : t("layout.logoutFinalTitle")}</strong>
                      <p>{logoutStep === 1 ? t("layout.logoutFirstMessage") : t("layout.logoutFinalMessage")}</p>
                      <div>
                        <button className="ghost" type="button" onClick={() => setLogoutStep(0)}>{t("common.cancel")}</button>
                        <button className="danger-action" type="button" onClick={() => logoutStep === 1 ? setLogoutStep(2) : logout()}>
                          {logoutStep === 1 ? t("layout.continueLogout") : t("layout.confirmLogout")}
                        </button>
                      </div>
                    </section>
                  )}
                </div>
              )}
            </div>
          </div>
        </header>

        {typeof children === "function" ? children({ openAccountSettings: () => setSettingsOpen(true) }) : children ?? <Outlet />}
        <TrackingEditorModal />
        <AccountSettingsModal open={settingsOpen} onClose={() => setSettingsOpen(false)} />
      </section>
      <LegalDocumentsModal document={legalDocument} onClose={() => setLegalDocument(null)} onSelectDocument={setLegalDocument} />
    </main>
  );
}
