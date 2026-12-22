import { useTranslation } from "react-i18next";

export const TYPES = ["ANIME", "MOVIE", "MANGA", "MANHWA"];
const STATUSES = ["RELEASING", "FINISHED", "NOT_YET_RELEASED", "CANCELLED", "HIATUS"];
export const emptyForm = type => ({
  title: "", type, description: "", coverImage: "", referenceUrl: "", status: "FINISHED",
  totalUnits: "", latestReleasedUnit: "", startYear: "", adultContent: false
});
const numberOrNull = value => value === "" ? null : Number(value);

export function submissionFormFrom(item) {
  return {
    title: item.title, type: item.type, description: item.description,
    coverImage: item.coverImage ?? "", referenceUrl: item.referenceUrl ?? "", status: item.status,
    totalUnits: item.totalUnits ?? "", latestReleasedUnit: item.latestReleasedUnit ?? "",
    startYear: item.startYear ?? "", adultContent: Boolean(item.adultContent)
  };
}

export function submissionPayload(form) {
  const movie = form.type === "MOVIE";
  return {
    ...form,
    title: form.title.trim(),
    description: form.description.trim(),
    totalUnits: movie ? null : numberOrNull(form.totalUnits),
    latestReleasedUnit: movie || form.status === "FINISHED" ? null : numberOrNull(form.latestReleasedUnit),
    startYear: numberOrNull(form.startYear)
  };
}

export function CatalogSubmissionFields({ form, field }) {
  const { t } = useTranslation();
  const movie = form.type === "MOVIE";
  const video = movie || form.type === "ANIME";

  return <>
    <div className="grid-2">
      <label>{t("modal.title")}<input required maxLength={180} value={form.title} onChange={event => field("title", event.target.value)} /></label>
      <label>{t("modal.type")}<select value={form.type} onChange={event => field("type", event.target.value)}>
        {TYPES.map(type => <option key={type} value={type}>{t(`common.${type.toLowerCase()}`)}</option>)}
      </select></label>
    </div>
    <label className="submission-adult-checkbox"><input type="checkbox" checked={Boolean(form.adultContent)} onChange={event => field("adultContent", event.target.checked)} />{t("submissions.adultContent")}</label>
    <label>{t("submissions.synopsis")}<textarea required rows={5} maxLength={4000} value={form.description} onChange={event => field("description", event.target.value)} /></label>
    <div className="grid-2">
      <label>{t("catalog.filterStatus")}<select value={form.status} onChange={event => field("status", event.target.value)}>
        {STATUSES.map(status => <option key={status} value={status}>{t(`catalog.statuses.${status}`)}</option>)}
      </select></label>
      <label>{t("submissions.year")}<input type="number" min={1800} max={2100} value={form.startYear} onChange={event => field("startYear", event.target.value)} /></label>
    </div>
    {!movie && <div className="grid-2">
      <label>{t(video ? "modal.totalEpisodes" : "modal.totalChapters")}<input type="number" min={1} max={9999999} value={form.totalUnits} onChange={event => field("totalUnits", event.target.value)} /></label>
      {form.status !== "FINISHED" && <label>{t(video ? "submissions.latestEpisode" : "submissions.latestChapter")}<input type="number" min={0} max={form.totalUnits || 9999999} value={form.latestReleasedUnit} onChange={event => field("latestReleasedUnit", event.target.value)} /></label>}
    </div>}
    <label>{t("submissions.cover")}<input type="url" pattern="https://.+" maxLength={500} placeholder="https://" value={form.coverImage} onChange={event => field("coverImage", event.target.value)} /></label>
    <label>{t("submissions.reference")}<input type="url" pattern="https://.+" maxLength={1000} placeholder="https://" value={form.referenceUrl} onChange={event => field("referenceUrl", event.target.value)} /></label>
  </>;
}
