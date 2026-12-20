import { Info, Save } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useTracker } from "../../context/TrackerContext";
import { Notice } from "../Notice/Notice";
import "./TrackingProgressForm.css";

export function TrackingProgressForm({ onSave, onClose, onDetails, editing = false, statusRef }) {
  const { t } = useTranslation();
  const { form, setForm, status, clearStatus, loading } = useTracker();
  const [formError, setFormError] = useState("");
  const isMovie = form.type === "MOVIE";
  const isVideo = isMovie || form.type === "ANIME";
  const isReleasing = form.catalogStatus?.toUpperCase() === "RELEASING";
  const knownTotal = form.totalChapters;
  const maximumUnit = Number(isReleasing ? form.latestReleasedUnit : knownTotal || form.latestReleasedUnit) || 0;
  const limitKind = isReleasing && form.latestReleasedUnit ? "latest" : knownTotal && !isReleasing ? "total" : form.latestReleasedUnit ? "latest" : "unknown";
  const progress = maximumUnit > 0 ? Math.min(100, Math.round((Number(form.currentChapter) || 0) / maximumUnit * 100)) : 0;
  const activeStatusLabel = isMovie ? t("movieStatus.READING") : isVideo ? t("detail.watching") : t("detail.reading");
  const unitLabel = isVideo ? t("detail.episode") : t("detail.chapter");

  function changeReadingStatus(readingStatus) {
    const completed = readingStatus === "COMPLETED";
    const atLatestRelease = readingStatus === "UP_TO_DATE";
    setForm({
      ...form,
      readingStatus,
      finished: completed,
      currentChapter: completed && isMovie ? maximumUnit || 1
        : (completed || atLatestRelease) && maximumUnit > 0 ? maximumUnit
        : isMovie ? 0 : form.currentChapter
    });
    setFormError("");
  }

  function changeChapter(rawValue) {
    const parsed = rawValue === "" ? "" : Math.max(0, Number(rawValue));
    const nextChapter = parsed === "" ? "" : maximumUnit > 0 ? Math.min(parsed, maximumUnit) : parsed;
    const noLongerAtEnd = ["COMPLETED", "UP_TO_DATE"].includes(form.readingStatus) && Number(nextChapter) < maximumUnit;
    setForm({
      ...form,
      currentChapter: nextChapter,
      readingStatus: noLongerAtEnd ? "READING" : form.readingStatus,
      finished: noLongerAtEnd ? false : form.finished
    });
    setFormError("");
  }

  async function submit(event) {
    event.preventDefault();
    if (loading) return;
    const current = Number(form.currentChapter);
    if (form.currentChapter === "" || !Number.isInteger(current) || current < 0 || (maximumUnit > 0 && current > maximumUnit)) {
      setFormError(t(maximumUnit > 0 ? "detail.progressError" : "detail.progressErrorUnknown", { max: maximumUnit }));
      return;
    }
    await onSave(event);
  }

  return (
    <form noValidate className="registration-form" onSubmit={submit}>
      <label>
        {t("detail.status")}
        <select ref={statusRef} value={form.readingStatus} onChange={(event) => changeReadingStatus(event.target.value)}>
          <option value="READING">{activeStatusLabel}</option>
          {isReleasing
            ? <option value="UP_TO_DATE" disabled={maximumUnit === 0}>{t(isMovie ? "movieStatus.UP_TO_DATE" : "detail.upToDate")}</option>
            : <option value="COMPLETED">{t(isMovie ? "movieStatus.COMPLETED" : "detail.finished")}</option>}
          <option value="PAUSED">{t(isMovie ? "movieStatus.PAUSED" : "readingStatus.PAUSED")}</option>
          <option value="DROPPED">{t(isMovie ? "movieStatus.DROPPED" : "detail.dropped")}</option>
        </select>
      </label>

      {!isMovie && <div className="registration-progress-grid">
        <div className="available-unit-card">
          <span>{limitKind === "total" ? t("detail.totalAvailable", { unit: unitLabel }) : t("detail.latestAvailable", { unit: unitLabel })}</span>
          <strong>{maximumUnit || "—"}</strong>
          <small>{limitKind === "unknown" ? t("detail.limitUnknown") : limitKind === "total" ? t("detail.finishedWork") : t("detail.ongoingWork")}</small>
        </div>
        <label>
          {t("detail.currentUnit", { unit: unitLabel })}
          <input type="number" inputMode="numeric" min="0" max={maximumUnit || undefined}
            value={form.currentChapter} onChange={(event) => changeChapter(event.target.value)}
            aria-invalid={Boolean(formError)} aria-describedby={formError ? "registration-error" : "registration-progress-help"} />
          <small id="registration-progress-help">{maximumUnit > 0 ? t("detail.progressLimit", { max: maximumUnit }) : t("detail.progressNoLimit")}</small>
        </label>
      </div>}

      {!isMovie && <div className="registration-progress" aria-label={t("modal.progress") }>
        <span>{t("modal.progress")}</span><strong>{progress}%</strong>
        <div><span style={{ width: `${progress}%` }} /></div>
      </div>}

      <label>
        {t("modal.notes")}
        <textarea rows="4" maxLength="1000" value={form.notes} placeholder={t("modal.reviewPlaceholder")}
          onChange={(event) => setForm({ ...form, notes: event.target.value })} />
        <small>{t("detail.reviewOptional")}</small>
      </label>

      <fieldset className="rating-fieldset">
        <legend>{t("detail.overallRating")}</legend>
        <div className="rating-options" role="radiogroup" aria-label={t("detail.overallRating") }>
          {Array.from({ length: 10 }, (_, index) => index + 1).map((value) => (
            <button type="button" role="radio" aria-checked={Number(form.score) === value} key={value}
              className={Number(form.score) === value ? "active" : ""}
              onClick={() => setForm({ ...form, score: Number(form.score) === value ? "" : value })}>{value}</button>
          ))}
        </div>
        <small>{t("detail.ratingOptional")}</small>
      </fieldset>

      <label className="registration-favorite">
        <input type="checkbox" checked={form.favorite} onChange={(event) => setForm({ ...form, favorite: event.target.checked })} />
        {t("modal.favorite")}
      </label>
      {formError && <p className="registration-error" id="registration-error" role="alert">{formError}</p>}
      <Notice message={status} onClose={clearStatus} />
      <div className="registration-form-actions">
        {onDetails && <button className="ghost registration-details-action" type="button" disabled={loading} onClick={onDetails}>
          <Info size={18} /> {t("tracking.openDetails")}
        </button>}
        <button className="ghost" type="button" disabled={loading} onClick={onClose}>{t("common.cancel")}</button>
        <button className="primary" disabled={loading || form.currentChapter === ""}>
          <Save size={18} /> {t(editing ? "common.save" : "detail.saveRegistration")}
        </button>
      </div>
    </form>
  );
}
