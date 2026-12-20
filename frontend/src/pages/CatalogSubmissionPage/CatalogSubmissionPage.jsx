import { BookOpen, CheckCircle2, FilePlus2, Send } from "lucide-react";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { Notice } from "../../components/Notice/Notice";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { apiRequest } from "../../services/api";
import "./CatalogSubmissionPage.css";

const TYPES = ["ANIME", "MOVIE", "MANGA", "MANHWA"];
const STATUSES = ["RELEASING", "FINISHED", "NOT_YET_RELEASED", "CANCELLED", "HIATUS"];
const emptyForm = type => ({
  title: "", type, description: "", coverImage: "", referenceUrl: "", status: "FINISHED",
  totalUnits: "", latestReleasedUnit: "", startYear: ""
});
const numberOrNull = value => value === "" ? null : Number(value);

export function CatalogSubmissionPage() {
  const { t } = useTranslation();
  const { token, user } = useAuth();
  const location = useLocation();
  const initialType = TYPES.includes(location.state?.type) ? location.state.type : "ANIME";
  const [form, setForm] = useState(() => emptyForm(initialType));
  const [page, setPage] = useState(0);
  const [history, setHistory] = useState({ items: [], totalPages: 0, page: 0 });
  const [revision, setRevision] = useState(0);
  const [historyLoading, setHistoryLoading] = useState(true);
  const [historyError, setHistoryError] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const movie = form.type === "MOVIE";
  const video = movie || form.type === "ANIME";

  useEffect(() => {
    const controller = new AbortController();
    setHistoryLoading(true);
    setHistoryError("");
    apiRequest(`/api/catalog-submissions?page=${page}`, { signal: controller.signal }, token)
      .then(data => { if (!controller.signal.aborted) setHistory(data); })
      .catch(err => { if (!controller.signal.aborted) setHistoryError(err.message); })
      .finally(() => { if (!controller.signal.aborted) setHistoryLoading(false); });
    return () => controller.abort();
  }, [token, page, revision]);

  function field(name, value) {
    setForm(previous => ({ ...previous, [name]: value }));
    setError("");
  }

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setError("");
    setMessage("");
    setBusy(true);
    try {
      await apiRequest("/api/catalog-submissions", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          title: form.title.trim(),
          description: form.description.trim(),
          totalUnits: movie ? null : numberOrNull(form.totalUnits),
          latestReleasedUnit: movie || form.status === "FINISHED" ? null : numberOrNull(form.latestReleasedUnit),
          startYear: numberOrNull(form.startYear)
        })
      }, token);
      setMessage(t("submissions.sent"));
      setForm(emptyForm(form.type));
      setPage(0);
      setRevision(value => value + 1);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return <div className="page-stack submission-page">
    <section className="panel submission-intro">
      <div><span className="eyebrow">{t("submissions.community")}</span><h2>{t("submissions.title")}</h2><p>{t("submissions.description")}</p></div>
      <FilePlus2 size={34} aria-hidden="true" />
    </section>
    <div className="submission-layout">
      <section className="panel">
        <h2>{t("submissions.formTitle")}</h2>
        <form className="stack submission-form" onSubmit={submit}>
          <div className="grid-2">
            <label>{t("modal.title")}<input required maxLength={180} value={form.title} onChange={event => field("title", event.target.value)} /></label>
            <label>{t("modal.type")}<select value={form.type} onChange={event => field("type", event.target.value)}>
              {TYPES.map(type => <option key={type} value={type}>{t(`common.${type.toLowerCase()}`)}</option>)}
            </select></label>
          </div>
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
          <p className="submission-credit-hint">{t("submissions.creditHint", { username: user?.username })}</p>
          {error && <p role="alert" className="submission-error">{error}</p>}
          {message && <p role="status" className="submission-success"><CheckCircle2 size={18}/>{message}</p>}
          <button type="submit" className="primary" disabled={busy || !form.title.trim() || !form.description.trim()}><Send size={17}/>{t(busy ? "submissions.sending" : "submissions.send")}</button>
        </form>
      </section>
      <section className="panel submission-history">
        <div className="panel-header"><h2>{t("submissions.mine")}</h2><button className="ghost" onClick={() => setRevision(value => value + 1)}>{t("common.reload")}</button></div>
        <Notice message={historyError} onClose={() => setHistoryError("")} />
        {historyLoading ? <LoadingSkeleton variant="list" count={3} label={t("common.loading")} /> : history.items.length === 0 ?
          <div className="empty compact"><BookOpen size={28}/><p>{t("submissions.noMine")}</p></div> :
          <div className="submission-list">{history.items.map(item => <article key={item.id} className="submission-history-item">
            <div><strong>{item.title}</strong><small>{t(`common.${item.type.toLowerCase()}`)}</small></div>
            <span className={`submission-status submission-status-${item.reviewStatus.toLowerCase()}`}>{t(`submissions.states.${item.reviewStatus}`)}</span>
            {item.catalogMediaId && <Link to={`/catalog/${item.type.toLowerCase()}/${item.catalogMediaId}`}>{t("catalog.viewDetails")}</Link>}
          </article>)}</div>}
        {history.totalPages > 1 && <div className="submission-pagination">
          <button type="button" className="ghost" disabled={historyLoading || page === 0} onClick={() => setPage(value => value - 1)}>{t("pagination.previous")}</button>
          <span>{page + 1} / {history.totalPages}</span>
          <button type="button" className="ghost" disabled={historyLoading || page + 1 >= history.totalPages} onClick={() => setPage(value => value + 1)}>{t("pagination.next")}</button>
        </div>}
      </section>
    </div>
  </div>;
}
