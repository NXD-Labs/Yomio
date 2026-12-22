import { Plus, ThumbsDown } from "lucide-react";
import { useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import "../CatalogMediaGrid/CatalogMediaGrid.css";

export function RecommendationList({ recommendations, onSelect, onDismiss, containerRef }) {
  const { t } = useTranslation();
  const dialogRef = useRef(null);
  const titleId = useId();
  const [selectedReason, setSelectedReason] = useState(null);

  function openReason(item) {
    setSelectedReason({ title: item.titleLocalized || item.title, text: recommendationReason(item, t) });
    dialogRef.current?.showModal();
  }

  if (recommendations.length === 0) {
    return <p className="muted">{t("recommendations.empty")}</p>;
  }

  return (
    <div className="catalog-grid recommendations-catalog-grid" ref={containerRef}>
      {recommendations.map((item) => (
        <article className={`catalog-card recommendation-card${item.coverImage ? "" : " catalog-card-no-cover"}`} key={item.id ?? item.anilistId ?? item.title}>
          {item.coverImage
            ? <img src={item.coverImage} alt={item.titleLocalized || item.title} />
            : <div className="catalog-card-placeholder" aria-hidden="true" />}
          <div className="catalog-card-body" tabIndex="0">
            <span className="pill">{mediaTypeLabel(item.type, t)}</span>
            <h3>{item.titleLocalized || item.title}</h3>
            <p>{buildDetail(item, t)}</p>
            {(item.recommendationReason || item.recommendationExplanation) && (
              <button type="button" className="recommendation-reason" onClick={() => openReason(item)}
                aria-label={t("recommendations.explanationFor", { title: item.titleLocalized || item.title })}
                title={recommendationReason(item, t)}>{recommendationReason(item, t)}</button>
            )}
            <div className="recommendation-card-actions">
              {onSelect && (
                <button className="primary catalog-detail-button" type="button" onClick={() => onSelect(item)}>
                  <Plus size={14} /> {t("catalog.viewDetails")}
                </button>
              )}
              {onDismiss && (
                <button className="recommendation-dismiss" type="button" onClick={() => onDismiss(item.id)}>
                  <ThumbsDown size={14}/> {t("recommendations.notInterested")}
                </button>
              )}
            </div>
          </div>
        </article>
      ))}
      <dialog ref={dialogRef} className="recommendation-reason-dialog" aria-labelledby={titleId} onClose={() => setSelectedReason(null)}>
        <h2 id={titleId}>{t("recommendations.whyThisTitle")}</h2>
        <h3>{selectedReason?.title}</h3>
        <p>{selectedReason?.text}</p>
        <button type="button" className="primary" onClick={() => dialogRef.current?.close()}>{t("recommendations.closeExplanation")}</button>
      </dialog>
    </div>
  );
}

function buildDetail(item, t) {
  const year = item.seasonYear || item.startYear;
  const video = item.type === "ANIME" || item.type === "MOVIE";
  const total = video ? item.episodes : item.chapters;
  const parts = [
    year,
    total ? `${total} ${video ? t("common.episodesShort") : t("common.chaptersShort")}` : null,
    item.averageScore ? `${item.averageScore}/100` : null
  ].filter(Boolean);
  return parts.length ? parts.join(" - ") : (item.status ? t(`catalog.statuses.${item.status}`, { defaultValue: item.status }) : t("common.anilistCatalog"));
}

function mediaTypeLabel(type, t) {
  if (type === "ANIME") return t("common.anime");
  if (type === "MOVIE") return t("common.movie");
  if (type === "MANHWA") return t("common.manhwa");
  return t("common.manga");
}

function recommendationReason(item, t) {
  const reason = item.recommendationReason;
  if (!reason) return item.recommendationExplanation;
  const genres = (reason.genres || []).map(value => {
    const genre = item.genres?.find(tag => tag.toLowerCase() === value) || value;
    return t(`genres.${genre}`, { defaultValue: genre });
  }).join(", ");
  return t(`recommendations.reasons.${reason.kind}`, {
    title: reason.title, genres, defaultValue: item.recommendationExplanation
  });
}
