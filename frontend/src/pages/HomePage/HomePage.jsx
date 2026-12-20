import { ArrowRight, BarChart3, BookOpen, Check, Film, Plus, Sparkles } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { RecommendationCarousel } from "../../components/RecommendationCarousel/RecommendationCarousel";
import { StatCard } from "../../components/StatCard/StatCard";
import { ListFilters, mediaTypeOptions } from "../../components/ListFilters/ListFilters";
import { mediaMatches } from "../../components/ListFilters/filterMatching";
import { TrackCard } from "../../components/TrackCard/TrackCard";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { useTracker } from "../../context/TrackerContext";
import { useRecommendations } from "../../hooks/useRecommendations";
import { ReleaseCalendarPage } from "../ReleaseCalendarPage/ReleaseCalendarPage";
import "./HomePage.css";

export function HomePage() {
  const { t } = useTranslation();
  const { stats, items, editItem, openNewTracking, initialLoading } = useTracker();
  const { items: recommendations, loading: recommendationsLoading, pending, error, retry } = useRecommendations();
  const navigate = useNavigate();
  const [recentType, setRecentType] = useState("");
  const [recommendationType, setRecommendationType] = useState("");
  const recentItems = items.filter(item => mediaMatches(item, "", recentType)).slice(0, 4);
  const firstRecommendations = recommendations.filter(item => mediaMatches(item, "", recommendationType)).slice(0, 4);

  function openEditor(item) {
    editItem(item);
    navigate("/tracking");
  }

  function useRecommendation(item) {
    navigate(`/catalog/${item.type.toLowerCase()}/${item.id}`, { state: { media: item } });
  }

  return (
    <div className="page-stack">
      {initialLoading ? <LoadingSkeleton variant="stats" count={6} label={t("common.loading")} /> : <section className="stats-grid">
        <StatCard icon={BarChart3} to="/tracking?type=ANIME" label={t("home.stats.anime")} value={stats.anime} detail={t("home.stats.inProgress", { count: stats.animeInProgress })} />
        <StatCard icon={BookOpen} to="/tracking?type=MANGA" label={t("home.stats.manga")} value={stats.manga} detail={t("home.stats.inProgress", { count: stats.mangaInProgress })} />
        <StatCard icon={BookOpen} to="/tracking?type=MANHWA" label={t("home.stats.manhwa")} value={stats.manhwa} detail={t("home.stats.inProgress", { count: stats.manhwaInProgress })} />
        <StatCard icon={Film} to="/tracking?type=MOVIE" label={t("home.stats.movies")} value={stats.movies} detail={t("home.stats.inProgress", { count: stats.moviesInProgress })} />
        <StatCard icon={Check} to="/tracking?status=COMPLETED" label={t("home.stats.completed")} value={stats.finished} detail={t("home.stats.closedEntries")} />
        <StatCard icon={Sparkles} to="/tracking?sort=score" label={t("home.stats.averageScore")} value={stats.averageScore} detail={t("home.stats.outOfTen")} />
      </section>}

      <section className="home-overview-grid">
        <section className="panel home-calendar-panel">
          <div className="panel-header">
            <div>
              <span className="eyebrow">{t("home.calendarEyebrow")}</span>
              <h2>{t("home.calendarTitle")}</h2>
            </div>
            <button className="ghost home-calendar-link" type="button" onClick={() => navigate("/calendar")}>
              {t("home.viewCalendar")} <ArrowRight size={17} />
            </button>
          </div>
          <ReleaseCalendarPage compact />
        </section>

        <section className="home-content-grid">
          <div className="panel home-tracking-panel">
          <div className="panel-header">
            <div>
              <span className="eyebrow">{t("home.trackingEyebrow")}</span>
              <h2>{t("home.recentActivity")}</h2>
            </div>
            <button className="primary" type="button" onClick={openNewTracking}>
              <Plus size={18} /> {t("home.new")}
            </button>
          </div>

          <ListFilters label={t("filters.recentActivity")} onClear={() => setRecentType("")} fields={[
            { key: "type", label: t("filters.type"), value: recentType, options: mediaTypeOptions(t), onChange: setRecentType }
          ]} />
          {initialLoading ? (
            <LoadingSkeleton variant="list" count={4} label={t("common.loading")} />
          ) : recentItems.length === 0 ? (
            <div className="empty compact">
              <BookOpen size={30} />
              <p>{t(items.length ? "filters.noResults" : "home.noTracking")}</p>
            </div>
          ) : (
            <div className="list home-tracking-list">
              {recentItems.map((item) => (
                <TrackCard key={item.id} item={item} onEdit={openEditor} />
              ))}
            </div>
          )}
          </div>

          <div className="panel home-recommendations-panel">
          <div className="panel-header">
            <div>
              <span className="eyebrow">{t("home.ideas")}</span>
              <h2>{t("home.recommendations")}</h2>
            </div>
            <button className="ghost home-recommendations-link" type="button" onClick={() => navigate("/recommendations")}>
              {t("home.viewAllRecommendations")} <ArrowRight size={17} />
            </button>
          </div>
          <ListFilters label={t("filters.recommendations")} onClear={() => setRecommendationType("")} fields={[
            { key: "type", label: t("filters.type"), value: recommendationType, options: mediaTypeOptions(t), onChange: setRecommendationType }
          ]} />
          {recommendationsLoading
            ? <LoadingSkeleton variant="list" count={3} label={t("recommendations.calculating")} />
            : pending || error
              ? <div role="status" className="empty compact"><p>{pending ? t("recommendations.stillCalculating") : t("recommendations.unavailable")}</p><button className="ghost" onClick={retry}>{t("recommendations.retry")}</button></div>
              : firstRecommendations.length === 0 && recommendations.length > 0
                ? <div className="empty compact"><p>{t("filters.noResults")}</p></div>
                : <RecommendationCarousel key={recommendationType} recommendations={firstRecommendations} onSelect={useRecommendation} />}
          </div>
        </section>
      </section>
    </div>
  );
}
