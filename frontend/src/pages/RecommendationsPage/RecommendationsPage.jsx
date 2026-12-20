import { Plus, RefreshCw } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";
import { RecommendationList } from "../../components/RecommendationList/RecommendationList";
import { Notice } from "../../components/Notice/Notice";
import { CatalogPagination } from "../../components/CatalogPagination/CatalogPagination";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { useTracker } from "../../context/TrackerContext";
import { useAuth } from "../../context/AuthContext";
import { useRecommendations } from "../../hooks/useRecommendations";
import "./RecommendationsPage.css";

export function RecommendationsPage() {
  const { t } = useTranslation();
  const { isAdmin, token } = useAuth();
  const { refreshCatalog, openNewTracking, dismissRecommendation, loadRecommendationPreferences, saveRecommendationPreferences, status, clearStatus, loading } = useTracker();
  const navigate = useNavigate();
  const location = useLocation();
  const view = location.state?.recommendationView ?? {};
  const [columns, setColumns] = useState(0);
  const page = view.page ?? 0;
  const size = view.size ?? (columns > 0 ? Math.min(columns * 2, 50) : 12);
  const typeFilter = view.type ?? "ANIME";
  const genre = view.genre ?? "";
  const publicationStatus = view.status ?? "";
  const maxLength = view.maxLength ?? "";
  const includeFinished = view.includeFinished ?? false;

  function changeView(changes) {
    navigate(location.pathname, {
      replace: true,
      state: { recommendationView: { ...view, size, page: 0, ...changes } }
    });
  }
  const [tasteGenres, setTasteGenres] = useState("");
  const [tasteFormats, setTasteFormats] = useState(["ANIME", "MANGA", "MANHWA", "MOVIE"]);
  const { items: recommendations, loading: recommendationsLoading, pending, error, retry } = useRecommendations({
    type: typeFilter, genre, status: publicationStatus,
    maxLength: Number.isSafeInteger(Number(maxLength)) && Number(maxLength) > 0 ? maxLength : "", includeFinished
  }, 300);
  const gridRef = useRef(null);

  useEffect(() => {
    let active = true;
    loadRecommendationPreferences().then(value => {
      if (!active) return;
      setTasteGenres((value.genres || []).join(", "));
      setTasteFormats(value.formats?.length ? value.formats : ["ANIME", "MANGA", "MANHWA", "MOVIE"]);
    });
    return () => { active = false; };
  }, [token]);

  async function saveTastes() {
    const saved = await saveRecommendationPreferences({
      genres: tasteGenres.split(",").map(value => value.trim()).filter(Boolean), formats: tasteFormats
    });
    if (saved && !saved.formats.length) setTasteFormats(["ANIME", "MANGA", "MANHWA", "MOVIE"]);
  }

  useEffect(() => {
    if (!gridRef.current) return undefined;
    const observer = new ResizeObserver(([entry]) => {
      const nextColumns = Math.max(1, Math.floor((entry.contentRect.width + 12) / 182));
      setColumns((current) => current === nextColumns ? current : nextColumns);
    });
    observer.observe(gridRef.current);
    return () => observer.disconnect();
  }, [recommendations.length]);

  const sizeOptions = useMemo(() => {
    const visibleColumns = Math.max(columns, 1);
    const options = [2, 3, 4].map((rows) => visibleColumns * rows).filter((value) => value <= 50);
    if (!options.includes(size)) options.push(size);
    return options.sort((a, b) => a - b);
  }, [columns, size]);
  const filteredRecommendations = useMemo(() => recommendations.filter((item) => item.type === typeFilter), [recommendations, typeFilter]);
  const totalPages = Math.ceil(filteredRecommendations.length / size);
  const visibleRecommendations = filteredRecommendations.slice(page * size, (page + 1) * size);

  useEffect(() => {
    if (!recommendationsLoading && !pending && !error && page > 0 && page >= totalPages) {
      changeView({ page: Math.max(totalPages - 1, 0) });
    }
  }, [page, totalPages, recommendationsLoading, pending, error]);

  function useRecommendation(item) {
    navigate(`/catalog/${item.type.toLowerCase()}/${item.id}`, { state: { media: item, fromRecommendations: true } });
  }

  return (
    <div className="panel recommendations-page">
      <div className="panel-header">
        <div>
          <span className="eyebrow">{t("recommendations.pending")}</span>
        </div>
        <div className="recommendations-actions">
          {isAdmin && (
            <button className="ghost" onClick={async () => { if (await refreshCatalog()) retry(); }} disabled={loading}>
              <RefreshCw size={18} /> {t("recommendations.refreshAnilist")}
            </button>
          )}
          <button className="primary" onClick={openNewTracking}>
            <Plus size={18} /> {t("recommendations.createTracking")}
          </button>
        </div>
      </div>
      <div className="recommendation-filters" aria-label={t("recommendations.filterByType")}>
        {["ANIME", "MANGA", "MANHWA", "MOVIE"].map((value) => (
          <button type="button" key={value} className={typeFilter === value ? "active" : ""}
            onClick={() => changeView({ type: value })}>
            {t(`common.${value.toLowerCase()}`)}
          </button>
        ))}
      </div>
      <details className="taste-selector">
        <summary>{t("recommendations.adjustTastes")}</summary>
        <p>{t("recommendations.tasteDescription")}</p>
        <div>
          <label>{t("recommendations.preferredGenres")}
            <input value={tasteGenres} onChange={event => setTasteGenres(event.target.value)} placeholder={t("recommendations.genreExample")} />
          </label>
          <fieldset>
            <legend>{t("recommendations.formats")}</legend>
            {["ANIME", "MANGA", "MANHWA", "MOVIE"].map(value => (
              <label key={value}>
                <input type="checkbox" checked={tasteFormats.includes(value)} onChange={event => setTasteFormats(current =>
                  event.target.checked ? [...current, value] : current.filter(item => item !== value))} />
                {t(`common.${value.toLowerCase()}`)}
              </label>
            ))}
          </fieldset>
          <button className="primary" type="button" onClick={saveTastes}>{t("recommendations.saveTastes")}</button>
        </div>
      </details>
      <div className="recommendation-advanced-filters">
        <label>{t("recommendations.genre")}<input value={genre} onChange={event => changeView({ genre: event.target.value })} placeholder={t("recommendations.genreExampleSingle")} /></label>
        <label>{t("recommendations.publication")}
          <select value={publicationStatus} onChange={event => changeView({ status: event.target.value })}>
            <option value="">{t("recommendations.anyStatus")}</option>
            {['RELEASING', 'FINISHED', 'NOT_YET_RELEASED'].map(value => <option key={value} value={value}>{t(`catalog.statuses.${value}`, { defaultValue: value })}</option>)}
          </select>
        </label>
        <label>{t("recommendations.maxLength")}<input type="number" min="1" step="1" value={maxLength} onChange={event => changeView({ maxLength: event.target.value })} placeholder={t("recommendations.noLimit")} /></label>
        <label className="recommendation-check"><input type="checkbox" checked={includeFinished} onChange={event => changeView({ includeFinished: event.target.checked })} /> {t("recommendations.includeFinished")}</label>
      </div>
      {recommendationsLoading
        ? <LoadingSkeleton variant="media-grid" count={size} label={t("recommendations.calculating")} />
        : pending || error ? <div className="empty compact" role="status"><p>{pending ? t("recommendations.stillCalculating") : t("recommendations.unavailable")}</p><button className="ghost" onClick={retry}>{t("recommendations.retry")}</button></div>
        : <RecommendationList recommendations={visibleRecommendations} onSelect={useRecommendation} onDismiss={dismissRecommendation} containerRef={gridRef} />}
      <CatalogPagination page={page} size={size} sizeOptions={sizeOptions} totalItems={filteredRecommendations.length}
        totalPages={totalPages} disabled={loading || recommendationsLoading || pending} onPageChange={nextPage => changeView({ page: nextPage })} onSizeChange={nextSize => changeView({ size: nextSize })} />
      <Notice message={status} onClose={clearStatus} />
    </div>
  );
}
