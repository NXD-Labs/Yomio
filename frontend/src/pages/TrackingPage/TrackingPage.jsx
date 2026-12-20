import { ArrowRight, BookOpen, Plus, Sparkles } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate, useSearchParams } from "react-router-dom";
import { RecommendationCarousel } from "../../components/RecommendationCarousel/RecommendationCarousel";
import { TrackCard } from "../../components/TrackCard/TrackCard";
import { ListFilters, mediaTypeOptions } from "../../components/ListFilters/ListFilters";
import { mediaMatches } from "../../components/ListFilters/filterMatching";
import { Notice } from "../../components/Notice/Notice";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { useTracker } from "../../context/TrackerContext";
import { useRecommendations } from "../../hooks/useRecommendations";
import "./TrackingPage.css";

export function TrackingPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const {
    status,
    clearStatus,
    items,
    deleteItem,
    editItem,
    openNewTracking,
    initialLoading
  } = useTracker();
  const { items: recommendations, loading: recommendationsLoading, pending, error, retry } = useRecommendations();
  const [params, setParams] = useSearchParams();
  const [recommendationType, setRecommendationType] = useState("");
  const listRef = useRef(null);
  const query = params.get("query") || "";
  const type = params.get("type") || "";
  const readingStatus = params.get("status") || "";
  const sort = params.get("sort") || "";
  const visibleItems = items.filter(item => mediaMatches(item, query, type)
    && (!readingStatus || (item.readingStatus ?? (item.finished ? "COMPLETED" : "READING")) === readingStatus)
    && (sort !== "score" || item.score != null));
  if (sort === "score") visibleItems.sort((a, b) => (b.score ?? -1) - (a.score ?? -1));
  const statusNamespace = type === "MOVIE" ? "movieStatus" : type === "ANIME" ? "viewingStatus" : "readingStatus";
  const statusOptions = [["", t("common.all")], ...["READING", "PAUSED", "UP_TO_DATE", "COMPLETED", "DROPPED"]
    .map(value => [value, value === "READING" && !type ? t("filters.inProgress") : t(`${statusNamespace}.${value}`)])];
  const trackingRecommendations = recommendations.filter(item => mediaMatches(item, "", recommendationType)).slice(0, 4);

  useEffect(() => { if (listRef.current) listRef.current.scrollTop = 0; }, [query, type, readingStatus, sort]);

  function updateFilter(key, value) {
    setParams(previous => {
      const next = new URLSearchParams(previous);
      if (value) next.set(key, value);
      else next.delete(key);
      return next;
    }, { replace: true });
  }

  function openRecommendation(item) {
    navigate(`/catalog/${item.type.toLowerCase()}/${item.id}`, { state: { media: item, recommendationView: { type: item.type } } });
  }

  return (
    <section className="tracking-page page-stack">
      <div className="tracking-layout">
        <div className="panel tracking-library">
          <div className="panel-header">
            <span className="eyebrow">{t("tracking.library")}</span>
            <button type="button" className="primary" onClick={openNewTracking}>
              <Plus size={18} aria-hidden="true" /> {t("tracking.newTracking")}
            </button>
          </div>
          <ListFilters label={t("filters.list")} query={query} onQueryChange={value => updateFilter("query", value)}
            onClear={() => setParams({}, { replace: true })} fields={[
              { key: "type", label: t("filters.type"), value: type, options: mediaTypeOptions(t), onChange: value => updateFilter("type", value) },
              { key: "status", label: t("filters.status"), value: readingStatus, options: statusOptions, onChange: value => updateFilter("status", value) },
              { key: "sort", label: t("filters.sort"), value: sort, options: [["", t("filters.recent")], ["score", t("filters.score")]], onChange: value => updateFilter("sort", value) }
            ]} />
          <Notice message={status} onClose={clearStatus} />

          <section ref={listRef} className="list tracking-list" aria-label={t("tracking.library")} tabIndex={0}>
            {initialLoading ? (
              <LoadingSkeleton variant="list" count={5} label={t("common.loading")} />
            ) : visibleItems.length === 0 ? (
              <div className="empty">
                <BookOpen size={34} aria-hidden="true" />
                <p>{t(items.length ? "filters.noResults" : "tracking.empty")}</p>
              </div>
            ) : (
              visibleItems.map((item) => (
                <TrackCard key={item.id} item={item} onEdit={editItem} onDelete={deleteItem} />
              ))
            )}
          </section>
        </div>

        <aside className="panel tracking-recommendations-panel" aria-label={t("tracking.recommendationsTitle")}>
          <div className="panel-header">
            <div>
              <span className="eyebrow">{t("tracking.recommendationsEyebrow")}</span>
              <h2>{t("tracking.recommendationsTitle")}</h2>
            </div>
            <button className="ghost tracking-recommendations-link" type="button" onClick={() => navigate("/recommendations")}>
              {t("tracking.viewRecommendations")} <ArrowRight size={16} />
            </button>
          </div>
          <ListFilters label={t("filters.recommendations")} onClear={() => setRecommendationType("")} fields={[
            { key: "type", label: t("filters.type"), value: recommendationType, options: mediaTypeOptions(t), onChange: setRecommendationType }
          ]} />
          {recommendationsLoading ? (
            <LoadingSkeleton variant="list" count={3} label={t("recommendations.calculating")} />
          ) : pending || error ? (
            <div role="status" className="empty compact"><p>{pending ? t("recommendations.stillCalculating") : t("recommendations.unavailable")}</p><button className="ghost" onClick={retry}>{t("recommendations.retry")}</button></div>
          ) : trackingRecommendations.length === 0 ? (
            <div className="empty compact tracking-recommendations-empty">
              <Sparkles size={28} />
              <p>{t(recommendations.length ? "filters.noResults" : "recommendations.empty")}</p>
            </div>
          ) : (
            <RecommendationCarousel key={recommendationType} recommendations={trackingRecommendations} onSelect={openRecommendation} />
          )}
        </aside>
      </div>
    </section>
  );
}
