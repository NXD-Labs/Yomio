import { ArrowLeft, BookMarked, BookOpen, Eye, Pencil, Play, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { useTracker } from "../../context/TrackerContext";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { TrackingProgressForm } from "../../components/TrackingProgressForm/TrackingProgressForm";
import { ListFilters } from "../../components/ListFilters/ListFilters";
import { textMatches } from "../../components/ListFilters/filterMatching";
import { Notice } from "../../components/Notice/Notice";
import { apiRequest } from "../../services/api";
import "./CatalogMediaDetailPage.css";

export function CatalogMediaDetailPage() {
  const { t, i18n } = useTranslation();
  const { id, type } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { token, isAdmin } = useAuth();
  const { setForm, saveItem, addToWishlist, editItem, startWishlistItem, editorOpen, items, wishlistItems, status, clearStatus, loading, initialLoading, releaseUpdates } = useTracker();
  const [media, setMedia] = useState(null);
  const [localizedDescription, setLocalizedDescription] = useState(null);
  const [translationPending, setTranslationPending] = useState(false);
  const spanish = i18n.resolvedLanguage?.startsWith("es");
  useEffect(() => {
    let active = true;
    setLocalizedDescription(null);
    setTranslationPending(Boolean(spanish && token));
    if (spanish && token) {
      apiRequest(`/api/catalog-localization/${id}`, { timeoutMs: 65000 }, token)
        .then(data => { if (active) setLocalizedDescription(data.description); })
        .catch(() => {})
        .finally(() => { if (active) setTranslationPending(false); });
    }
    return () => { active = false; };
  }, [id, token, spanish]);
  const [detailLoading, setDetailLoading] = useState(true);
  const observedReleaseVersion = useRef(releaseUpdates.version);
  const [registrationOpen, setRegistrationOpen] = useState(false);
  const registerButtonRef = useRef(null);
  const dialogRef = useRef(null);
  const statusRef = useRef(null);

  useEffect(() => {
    let active = true;
    setMedia(null);
    setDetailLoading(true);
    apiRequest(`/api/catalog/${id}`, {}, token)
      .then((data) => active && setMedia(data))
      .catch(() => active && setMedia(null))
      .finally(() => active && setDetailLoading(false));
    return () => { active = false; };
  }, [id, token]);

  useEffect(() => {
    if (releaseUpdates.version === observedReleaseVersion.current || registrationOpen) return;
    observedReleaseVersion.current = releaseUpdates.version;
    if (!releaseUpdates.reconnect && !releaseUpdates.ids.includes(Number(id))) return;
    let active = true;
    apiRequest(`/api/catalog/${id}`, {}, token)
      .then(data => { if (active) setMedia(data); })
      .catch(() => {});
    return () => { active = false; };
  }, [releaseUpdates, id, token, registrationOpen]);

  useEffect(() => {
    if (!registrationOpen) return undefined;
    const previousFocus = document.activeElement;
    statusRef.current?.focus();

    function handleKeyDown(event) {
      if (event.key === "Escape") {
        event.preventDefault();
        if (!loading) setRegistrationOpen(false);
        return;
      }
      if (event.key !== "Tab") return;
      const focusable = dialogRef.current?.querySelectorAll(
        'button:not([disabled]), select:not([disabled]), input:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
      );
      if (!focusable?.length) return;
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
      (previousFocus?.isConnected ? previousFocus : registerButtonRef.current)?.focus();
    };
  }, [registrationOpen, loading]);

  const isVideo = media?.type === "ANIME" || media?.type === "MOVIE";
  const trackedItem = items.find((item) => item.catalogMediaId === media?.id);
  const pendingItem = wishlistItems.find((item) => item.catalogMediaId === media?.id);
  const inTracking = Boolean(trackedItem);
  const inWishlist = Boolean(pendingItem);
  const isRegistered = inTracking || inWishlist;

  function openRegistration() {
    clearStatus();
    setForm(createTrackForm(media));
    setRegistrationOpen(true);
  }

  function closeRegistration() {
    if (loading) return;
    setRegistrationOpen(false);
    clearStatus();
  }

  async function submit(event) {
    event.preventDefault();
    if (isRegistered || initialLoading || loading) return;
    const saved = await saveItem(event);
    if (saved) {
      setRegistrationOpen(false);
    }
  }

  async function savePending() {
    clearStatus();
    await addToWishlist(media.id, false);
  }

  const fromRecommendations = location.state?.fromRecommendations;
  const recommendationView = location.state?.recommendationView;
  const backLabel = fromRecommendations || recommendationView ? "detail.backToRecommendations"
    : location.state?.fromWishlist ? "detail.backToWishlist" : "detail.backToCatalog";

  function returnToList() {
    if (fromRecommendations || location.state?.fromCatalog) navigate(-1);
    else if (recommendationView) navigate("/recommendations", { state: { recommendationView } });
    else if (location.state?.fromWishlist) navigate("/wishlist");
    else navigate(`/catalog/${type}`);
  }
  if (detailLoading) return <LoadingSkeleton variant="detail" label={t("common.loading")} />;
  if (!media) return <div className="empty"><BookOpen size={34} /><p>{t("detail.notFound")}</p></div>;

  return (
    <div className="media-detail-page page-stack">
      <button className="ghost detail-back" type="button" onClick={returnToList}>
        <ArrowLeft size={18} /> {t(backLabel)}
      </button>

      <section className="media-detail-hero panel">
        {media.coverImage && <img className="media-detail-cover" src={media.coverImage} referrerPolicy="no-referrer" alt={`Portada de ${media.titleLocalized || media.title}`} />}
        <div className="media-detail-copy">
          <span className="pill">{mediaTypeLabel(media.type, t)}</span>
          <h2>{media.titleLocalized || media.title}</h2>
          {media.titleLocalized && media.titleLocalized !== media.title && <p className="media-detail-original-title">{media.title}</p>}
          {media.addedBy && <small className="media-contributor">{t("submissions.addedBy", { username: media.addedBy })}</small>}
          <p className="media-detail-meta">{buildMetadata(media, t)}</p>
          {media.genres?.length > 0 && <p className="media-detail-genres">{media.genres.map(genre => t(`genres.${genre}`, { defaultValue: genre })).join(" · ")}</p>}
          {(media.description || (spanish && localizedDescription)) && <p className="media-detail-description">{spanish && localizedDescription ? localizedDescription : media.description}</p>}
          {spanish && media.description && !localizedDescription && <small>{t(translationPending ? "detail.translating" : "detail.originalDescription")}</small>}
        </div>
      </section>

      <section className="detail-actions-panel panel" aria-labelledby="detail-actions-title">
        <div>
          <span className="eyebrow">{t("detail.yourLibrary")}</span>
          <h2 id="detail-actions-title">{t(inTracking ? "detail.inTracking" : inWishlist ? "detail.inWishlist" : initialLoading ? "common.loading" : "detail.whatNext")}</h2>
          {!isRegistered && !initialLoading && <p>{t("detail.actionHint")}</p>}
        </div>
        {!isRegistered && !initialLoading && <div className="detail-primary-actions">
          <button ref={registerButtonRef} className="primary" type="button" disabled={loading} onClick={openRegistration}>
            {isVideo ? <Eye size={18} /> : <BookOpen size={18} />}
            {isVideo ? t("detail.registerViewing") : t("detail.registerReading")}
          </button>
          <button className="ghost" type="button" disabled={loading} onClick={savePending}>
            <BookMarked size={18} /> {t("detail.addWishlist")}
          </button>
        </div>}
        {!initialLoading && inTracking && <div className="detail-primary-actions">
          <button className="primary" type="button" disabled={loading} onClick={() => editItem(trackedItem)}>
            <Pencil size={18} /> {t("tracking.editProgress")}
          </button>
        </div>}
        {!initialLoading && !inTracking && inWishlist && <div className="detail-primary-actions">
          <button className="primary" type="button" disabled={loading} onClick={() => startWishlistItem(pendingItem.id)}>
            <Play size={18} /> {t("wishlist.startTracking")}
          </button>
        </div>}
        {!registrationOpen && !editorOpen && <Notice message={status} onClose={clearStatus} />}
      </section>

      {isAdmin && media.anilistId == null && <ManualContentClassification media={media} token={token} onSaved={() => {
        apiRequest(`/api/catalog/${id}`, {}, token).then(setMedia).catch(() => setMedia(null));
      }} />}
      {isAdmin && ["MANGA", "MANHWA"].includes(media.type) && <ChapterReleaseEditor key={media.id} mediaId={media.id} token={token} />}

      {registrationOpen && (
        <div className="registration-backdrop" role="presentation" onMouseDown={(event) => {
          if (event.target === event.currentTarget) closeRegistration();
        }}>
          <section ref={dialogRef} className="registration-modal" role="dialog" aria-modal="true"
            aria-labelledby="registration-title" aria-describedby="registration-description">
            <header className="registration-modal-header">
              <div>
                <span className="eyebrow">{mediaTypeLabel(media.type, t)}</span>
                <h2 id="registration-title">{isVideo ? t("detail.registerViewing") : t("detail.registerReading")}</h2>
                <p id="registration-description">{media.titleLocalized || media.title}</p>
              </div>
              <button className="icon-button" type="button" onClick={closeRegistration} disabled={loading}
                aria-label={t("common.close")}><X size={19} /></button>
            </header>

            <TrackingProgressForm onSave={submit} onClose={closeRegistration} statusRef={statusRef} />
          </section>
        </div>
      )}
    </div>
  );
}

function createTrackForm(media) {
  const video = media.type === "ANIME" || media.type === "MOVIE";
  return {
    catalogMediaId: media.id,
    latestReleasedUnit: media.latestReleasedUnit ?? null,
    catalogStatus: media.status ?? null,
    title: media.titleLocalized || media.title,
    type: media.type,
    currentChapter: 0,
    totalChapters: (video ? media.episodes : media.chapters) ?? "",
    readingStatus: "READING",
    score: "",
    finished: false,
    notes: "",
    favorite: false
  };
}

function mediaTypeLabel(type, t) {
  if (type === "ANIME") return t("common.anime");
  if (type === "MOVIE") return t("common.movie");
  if (type === "MANHWA") return t("common.manhwa");
  return t("common.manga");
}

function buildMetadata(media, t) {
  const video = media.type === "ANIME" || media.type === "MOVIE";
  const total = video ? media.episodes : media.chapters;
  return [media.startYear || media.seasonYear, total && media.type !== "MOVIE" ? `${total} ${video ? t("common.episodesShort") : t("common.chaptersShort")}` : null, media.status ? t(`catalog.statuses.${media.status}`, { defaultValue: media.status }) : null, media.averageScore ? `${media.averageScore}/100` : null]
    .filter(Boolean).join(" · ");
}

function ManualContentClassification({ media, token, onSaved }) {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function classify(adultContent) {
    setBusy(true);
    setError("");
    try {
      await apiRequest(`/api/admin/catalog/${media.id}/adult-content`, {
        method: "PUT", body: JSON.stringify({ adultContent })
      }, token);
      onSaved();
    } catch (requestError) { setError(requestError.message); }
    finally { setBusy(false); }
  }
  return <section className="panel stack">
    <h2>{t("submissions.classifyAdult")}</h2>
    <div className="tracking-form-actions">
      <button className="ghost" type="button" disabled={busy} onClick={() => classify(true)}>{t("submissions.markAdult")}</button>
      <button className="ghost" type="button" disabled={busy} onClick={() => classify(false)}>{t("submissions.markGeneral")}</button>
    </div>
    {error && <p role="alert">{error}</p>}
  </section>;
}

function ChapterReleaseEditor({ mediaId, token }) {
  const { t } = useTranslation();
  const [chapter, setChapter] = useState("");
  const [date, setDate] = useState("");
  const [sourceUrl, setSourceUrl] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const [confirmed, setConfirmed] = useState([]);
  const [releaseQuery, setReleaseQuery] = useState("");
  const visibleReleases = confirmed.filter(release =>
    textMatches(releaseQuery, release.unit, new Date(release.releaseAt).toLocaleString(), release.sourceUrl));
  const adminPath = `/api/admin/catalog/${mediaId}/chapter-releases`;

  useEffect(() => {
    let active = true;
    apiRequest(adminPath, {}, token).then(data => { if (active) setConfirmed(data); })
      .catch(error => { if (active) setMessage(error.message); });
    return () => { active = false; };
  }, [adminPath, token]);

  function selectRelease(release) {
    const localDate = new Date(release.releaseAt);
    localDate.setMinutes(localDate.getMinutes() - localDate.getTimezoneOffset());
    setChapter(release.unit);
    setDate(localDate.toISOString().slice(0, 16));
    setSourceUrl(release.sourceUrl);
  }

  async function save(event) {
    event.preventDefault();
    setBusy(true);
    setMessage("");
    try {
      await apiRequest(adminPath, {
        method: "PUT", body: JSON.stringify({ chapter: Number(chapter), releaseAt: new Date(date).toISOString(), sourceUrl })
      }, token);
      setConfirmed(await apiRequest(adminPath, {}, token));
      setMessage(t("calendar.chapterSaved"));
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  }

  async function cancelRelease() {
    if (!chapter || !window.confirm(t("calendar.confirmCancelChapter", { chapter }))) return;
    setBusy(true);
    setMessage("");
    try {
      await apiRequest(`${adminPath}?chapter=${encodeURIComponent(chapter)}`, { method: "DELETE" }, token);
      setConfirmed(await apiRequest(adminPath, {}, token));
      setMessage(t("calendar.chapterCancelled"));
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  }

  return <section className="panel stack">
    <h2>{t("calendar.manageChapters")}</h2>
    <p>{t("calendar.manageChaptersHint")}</p>
    <div className="chapter-source-links" aria-label={t("calendar.reviewSources")}>
      <span>{t("calendar.reviewSources")}</span>
      {[["K MANGA", "https://kmanga.kodansha.com/"], ["WEBTOON", "https://www.webtoons.com/"],
        ["KanX", "https://kanx.app/"], ["LectorXD", "https://lectorxd.com/"]].map(([name, url]) =>
        <a key={name} className="ghost" href={url} target="_blank" rel="noopener noreferrer">{name}</a>)}
    </div>
    {confirmed.length > 0 && <ListFilters label={t("filters.releases")} queryLabel={t("filters.searchRelease")}
      query={releaseQuery} onQueryChange={setReleaseQuery} onClear={()=>setReleaseQuery("")} />}
    {confirmed.length > 0 && visibleReleases.length === 0 && <p className="muted">{t("filters.noResults")}</p>}
    {visibleReleases.length > 0 && <div className="list">{visibleReleases.map(release => <button key={release.unit} className="ghost" type="button" onClick={() => selectRelease(release)}>
      {t("calendar.chapter", { number: release.unit })} · {new Date(release.releaseAt).toLocaleString()}
    </button>)}</div>}
    <form className="stack" onSubmit={save}>
      <div className="grid-2">
        <label>{t("detail.chapter")}<input type="number" min="0" max="9999999" step="0.001" value={chapter} onChange={event => setChapter(event.target.value)} required /></label>
        <label>{t("calendar.releaseDate")}<input type="datetime-local" value={date} onChange={event => setDate(event.target.value)} required /></label>
      </div>
      <label>{t("calendar.officialSource")}<input type="url" maxLength={1000} value={sourceUrl} onChange={event => setSourceUrl(event.target.value)} placeholder="https://" required /></label>
      <div className="tracking-form-actions">
        <button className="ghost" type="button" disabled={busy || !chapter} onClick={cancelRelease}>{t("calendar.cancelChapter")}</button>
        <button className="primary" disabled={busy}>{t("common.save")}</button>
      </div>
      {message && <p role="status">{message}</p>}
    </form>
  </section>;
}
