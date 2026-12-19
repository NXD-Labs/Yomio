import { ArrowRight, BookOpen, Plus, Sparkles } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useNavigate, useSearchParams } from "react-router-dom";
import { RecommendationCarousel } from "../../components/RecommendationCarousel/RecommendationCarousel";
import { TrackCard } from "../../components/TrackCard/TrackCard";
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
  const [params] = useSearchParams();
  const visibleItems = items.filter(item => (!params.get("type") || item.type === params.get("type"))
    && (!params.get("status") || item.readingStatus === params.get("status"))
    && (params.get("sort") !== "score" || item.score != null));
  if (params.get("sort") === "score") visibleItems.sort((a, b) => (b.score ?? -1) - (a.score ?? -1));
  const typeLabel = { ANIME: "common.anime", MANGA: "common.manga", MANHWA: "common.manhwa", MOVIE: "common.movie" }[params.get("type")];
  const filterLabel = typeLabel ? t(typeLabel) : params.get("status") === "COMPLETED" ? t("home.stats.completed") : params.get("sort") === "score" ? t("tracking.ratedTitles") : null;
  const trackingRecommendations = recommendations.slice(0, 4);

  function openRecommendation(item) {
    navigate(`/catalog/${item.type.toLowerCase()}/${item.id}`, { state: { media: item } });
  }

  return (
    <section className="tracking-page page-stack">
      <div className="tracking-layout">
        <div className="panel tracking-library">
          <div className="panel-header">
            <span className="eyebrow">{t("tracking.library")}{filterLabel && ` · ${filterLabel}`}</span>
            {params.size > 0 && <button className="ghost" onClick={() => navigate("/tracking")}>{t("common.all")}</button>}
            <button type="button" className="primary" onClick={openNewTracking}>
              <Plus size={18} aria-hidden="true" /> {t("tracking.newTracking")}
            </button>
          </div>
          <Notice message={status} onClose={clearStatus} />

          <section className="list" aria-label={t("tracking.library")}>
            {initialLoading ? (
              <LoadingSkeleton variant="list" count={5} label={t("common.loading")} />
            ) : visibleItems.length === 0 ? (
              <div className="empty">
                <BookOpen size={34} aria-hidden="true" />
                <p>{t("tracking.empty")}</p>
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
          {recommendationsLoading ? (
            <LoadingSkeleton variant="list" count={3} label={t("recommendations.calculating")} />
          ) : pending || error ? (
            <div role="status" className="empty compact"><p>{pending ? t("recommendations.stillCalculating") : t("recommendations.unavailable")}</p><button className="ghost" onClick={retry}>{t("recommendations.retry")}</button></div>
          ) : trackingRecommendations.length === 0 ? (
            <div className="empty compact tracking-recommendations-empty">
              <Sparkles size={28} />
              <p>{t("recommendations.empty")}</p>
            </div>
          ) : (
            <RecommendationCarousel recommendations={trackingRecommendations} onSelect={openRecommendation} />
          )}
        </aside>
      </div>
    </section>
  );
}
