import { BookOpen, CheckCircle2, FilePlus2, Send } from "lucide-react";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { ListFilters, mediaTypeOptions } from "../../components/ListFilters/ListFilters";
import { useSubmittedFilters } from "../../components/ListFilters/useSubmittedFilters";
import { Notice } from "../../components/Notice/Notice";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";
import { apiRequest } from "../../services/api";
import { CatalogSubmissionFields, TYPES, emptyForm, submissionPayload } from "../../components/CatalogSubmissionFields/CatalogSubmissionFields";
import "./CatalogSubmissionPage.css";

export function CatalogSubmissionPage() {
  const { t } = useTranslation();
  const { token, user } = useAuth();
  const location = useLocation();
  const initialType = TYPES.includes(location.state?.type) ? location.state.type : "ANIME";
  const [form, setForm] = useState(() => emptyForm(initialType));
  const [page, setPage] = useState(0);
  const filters = useSubmittedFilters({ query: "", type: "", status: "" });
  const [history, setHistory] = useState({ items: [], totalPages: 0, page: 0 });
  const [revision, setRevision] = useState(0);
  const [historyLoading, setHistoryLoading] = useState(true);
  const [historyError, setHistoryError] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    setHistoryLoading(true);
    setHistoryError("");
    const params = new URLSearchParams(filters.queryString);
    params.set("page", String(page));
    apiRequest(`/api/catalog-submissions?${params}`, { signal: controller.signal }, token)
      .then(data => { if (!controller.signal.aborted) { setHistory(data); if (page > 0 && page >= data.totalPages) setPage(Math.max(0, data.totalPages - 1)); } })
      .catch(err => { if (!controller.signal.aborted) setHistoryError(err.message); })
      .finally(() => { if (!controller.signal.aborted) setHistoryLoading(false); });
    return () => controller.abort();
  }, [token, page, revision, filters.queryString]);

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
        body: JSON.stringify(submissionPayload(form))
      }, token);
      setMessage(t("submissions.sent"));
      setForm(emptyForm(form.type));
      setPage(0);
      filters.clear();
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
          <CatalogSubmissionFields form={form} field={field} />
          <p className="submission-credit-hint">{t("submissions.creditHint", { username: user?.username })}</p>
          {error && <p role="alert" className="submission-error">{error}</p>}
          {message && <p role="status" className="submission-success"><CheckCircle2 size={18}/>{message}</p>}
          <button type="submit" className="primary" disabled={busy || !form.title.trim() || !form.description.trim()}><Send size={17}/>{t(busy ? "submissions.sending" : "submissions.send")}</button>
        </form>
      </section>
      <section className="panel submission-history">
        <div className="panel-header"><h2>{t("submissions.mine")}</h2><button className="ghost" onClick={() => setRevision(value => value + 1)}>{t("common.reload")}</button></div>
        <ListFilters label={t("filters.proposals")} query={filters.draft.query} onQueryChange={value => filters.change("query", value)}
          applied={filters.applied} disabled={historyLoading} onSubmit={() => { filters.apply(); setPage(0); }}
          onClear={() => { filters.clear(); setPage(0); }} fields={[
            { key: "type", label: t("filters.type"), value: filters.draft.type, options: mediaTypeOptions(t), onChange: value => filters.change("type", value) },
            { key: "status", label: t("filters.status"), value: filters.draft.status, options: [["", t("common.all")], ...["PENDING", "APPROVED", "REJECTED"].map(value => [value, t(`submissions.states.${value}`)])], onChange: value => filters.change("status", value) }
          ]} />
        <Notice message={historyError} onClose={() => setHistoryError("")} />
        {historyLoading ? <LoadingSkeleton variant="list" count={3} label={t("common.loading")} /> : history.items.length === 0 ?
          <div className="empty compact"><BookOpen size={28}/><p>{t(filters.applied ? "filters.noResults" : "submissions.noMine")}</p></div> :
          <div className="submission-list">{history.items.map(item => <article key={item.id} className="submission-history-item">
            <div><strong>{item.title}</strong><small>{t(`common.${item.type.toLowerCase()}`)}</small></div>
            <span className={`submission-status submission-status-${item.reviewStatus.toLowerCase()}`}>{t(`submissions.states.${item.reviewStatus}`)}</span>
            {item.reviewStatus === "REJECTED" && <div className="submission-rejection-reason">
              <strong>{t("submissions.rejectionReason")}</strong>
              <p>{item.rejectionReason || t("submissions.noRejectionReason")}</p>
            </div>}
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
