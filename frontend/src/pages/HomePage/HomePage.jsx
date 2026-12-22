import { ArrowRight, BarChart3, Bookmark, BookOpen, Check, FilePlus2, Film, Plus, ShieldCheck, Sparkles } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link, useNavigate } from "react-router-dom";
import { RecommendationCarousel } from "../../components/RecommendationCarousel/RecommendationCarousel";
import { StatCard } from "../../components/StatCard/StatCard";
import { TrackCard } from "../../components/TrackCard/TrackCard";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { useAuth } from "../../context/AuthContext";
import { useTracker } from "../../context/TrackerContext";
import { useRecommendations } from "../../hooks/useRecommendations";
import { ReleaseCalendarPage } from "../ReleaseCalendarPage/ReleaseCalendarPage";
import "./HomePage.css";

export function HomePage({ openAccountSettings }) {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { stats, items, wishlistItems, editItem, openNewTracking, initialLoading } = useTracker();
  const { items: recommendations, loading: recommendationsLoading, pending, error, retry } = useRecommendations();
  const navigate = useNavigate();
  const recentItems = items.slice(0, 4);
  const firstRecommendations = recommendations.slice(0, 4);

  function openEditor(item) {
    editItem(item);
    navigate("/tracking");
  }

  function useRecommendation(item) {
    navigate(`/catalog/${item.type.toLowerCase()}/${item.id}`, { state: { media: item, recommendationView: { type: item.type } } });
  }

  return (
    <div className="page-stack home-page">
      {initialLoading ? <LoadingSkeleton variant="stats" count={6} label={t("common.loading")} /> : <section className="stats-grid">
        <StatCard icon={BarChart3} to="/tracking?type=ANIME" label={t("home.stats.anime")} value={stats.anime} detail={t("home.stats.inProgress", { count: stats.animeInProgress })} />
        <StatCard icon={BookOpen} to="/tracking?type=MANGA" label={t("home.stats.manga")} value={stats.manga} detail={t("home.stats.inProgress", { count: stats.mangaInProgress })} />
        <StatCard icon={BookOpen} to="/tracking?type=MANHWA" label={t("home.stats.manhwa")} value={stats.manhwa} detail={t("home.stats.inProgress", { count: stats.manhwaInProgress })} />
        <StatCard icon={Film} to="/tracking?type=MOVIE" label={t("home.stats.movies")} value={stats.movies} detail={t("home.stats.inProgress", { count: stats.moviesInProgress })} />
        <StatCard icon={Check} to="/tracking?status=COMPLETED" label={t("home.stats.completed")} value={stats.finished} detail={t("home.stats.closedEntries")} />
        <StatCard icon={Sparkles} to="/tracking?sort=score" label={t("home.stats.averageScore")} value={stats.averageScore} detail={t("home.stats.outOfTen")} />
      </section>}

      <div className="home-shortcuts">
        <Link className="home-shortcut" to="/wishlist">
          <Bookmark aria-hidden="true" /><span><strong>{t("home.wishlist")}</strong><small>{initialLoading ? t("common.loading") : t("home.wishlistCount", { count: wishlistItems.length })}</small></span><ArrowRight size={18} aria-hidden="true" />
        </Link>
        <Link className="home-shortcut" to="/catalog/submit">
          <FilePlus2 aria-hidden="true" /><span><strong>{t("home.suggestTitle")}</strong><small>{t("home.suggestDetail")}</small></span><ArrowRight size={18} aria-hidden="true" />
        </Link>
        <button className="home-shortcut" type="button" onClick={openAccountSettings}>
          <ShieldCheck aria-hidden="true" /><span><strong>{t("home.contentPreferences")}</strong><small>{t(user?.showAdultContent ? "home.adultVisible" : "home.adultHidden")}</small></span><ArrowRight size={18} aria-hidden="true" />
        </button>
      </div>

      <section className="home-overview-grid">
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

          {initialLoading ? (
            <LoadingSkeleton variant="list" count={4} label={t("common.loading")} />
          ) : recentItems.length === 0 ? (
            <div className="empty compact">
              <BookOpen size={30} />
              <p>{t("home.noTracking")}</p>
            </div>
          ) : (
            <div className="list home-tracking-list">
              {recentItems.map((item) => (
                <TrackCard key={item.id} item={item} onEdit={openEditor} />
              ))}
            </div>
          )}
          <Link className="ghost home-tracking-link" to="/tracking">{t("home.viewTracking")} <ArrowRight size={17} /></Link>
        </div>

        <aside className="home-side">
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
            {recommendationsLoading
              ? <LoadingSkeleton variant="list" count={3} label={t("recommendations.calculating")} />
              : pending || error
                ? <div role="status" className="empty compact"><p>{pending ? t("recommendations.stillCalculating") : t("recommendations.unavailable")}</p><button className="ghost" onClick={retry}>{t("recommendations.retry")}</button></div>
                : firstRecommendations.length > 0
                  ? <RecommendationCarousel recommendations={firstRecommendations} onSelect={useRecommendation} />
                  : <div className="empty compact"><p>{t("recommendations.empty")}</p></div>}
          </div>
        </aside>
      </section>
    </div>
  );
}
