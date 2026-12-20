import { Check, ExternalLink, Inbox, X } from "lucide-react";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useAuth } from "../../context/AuthContext";
import { useTracker } from "../../context/TrackerContext";
import { apiRequest } from "../../services/api";
import { Notice } from "../../components/Notice/Notice";
import { LoadingSkeleton } from "../../components/LoadingSkeleton/LoadingSkeleton";

export function AdminCatalogSubmissions({ refreshKey }) {
  const { t } = useTranslation();
  const { token } = useAuth();
  const { catalogSubmissionRevision } = useTracker();
  const [page, setPage] = useState(0);
  const [queue, setQueue] = useState({ items: [], totalItems: 0, totalPages: 0 });
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(null);
  const [message, setMessage] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    apiRequest(`/api/admin/catalog-submissions?page=${page}`, { signal: controller.signal }, token)
      .then(data => {
        if (controller.signal.aborted) return;
        setQueue(data);
        if (page > 0 && page >= data.totalPages) setPage(Math.max(0, data.totalPages - 1));
      })
      .catch(err => { if (!controller.signal.aborted) setMessage(err.message); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [page, revision, refreshKey, token, catalogSubmissionRevision]);

  async function review(item, decision) {
    if (busy !== null) return;
    setBusy(item.id);
    setMessage("");
    try {
      await apiRequest(`/api/admin/catalog-submissions/${item.id}/review`, {
        method: "PATCH", body: JSON.stringify({ decision })
      }, token);
      setMessage(t(decision === "APPROVED" ? "submissions.approvedMessage" : "submissions.rejectedMessage", { title: item.title }));
      setQueue(previous => ({ ...previous, items: previous.items.filter(row => row.id !== item.id), totalItems: Math.max(0, previous.totalItems - 1) }));
      setRevision(value => value + 1);
    } catch (err) {
      setMessage(err.message);
    } finally {
      setBusy(null);
    }
  }

  return <section className="panel admin-submissions" aria-labelledby="admin-submissions-title">
    <div className="panel-header admin-section-heading">
      <div><span className="eyebrow">{t("submissions.community")}</span><h2 id="admin-submissions-title">{t("submissions.reviewTitle")}</h2></div>
      <span className="pill"><Inbox size={15}/>{t("submissions.pendingCount", { count: queue.totalItems })}</span>
    </div>
    <p className="muted">{t("submissions.reviewHint")}</p>
    <Notice message={message} onClose={() => setMessage("")} />
    {loading && queue.items.length === 0 ? <LoadingSkeleton variant="list" count={2} label={t("common.loading")} /> : queue.items.length === 0 ?
      <div className="empty compact"><Check size={28}/><p>{t("submissions.noPending")}</p></div> :
      <div className="admin-submission-list">{queue.items.map(item => <article className="admin-submission-card" key={item.id}>
        <div className="admin-submission-details">
          <span className="pill">{t(`common.${item.type.toLowerCase()}`)}</span>
          <h3>{item.title}</h3>
          <small>{t("submissions.addedBy", { username: item.username })} · {new Date(item.createdAt).toLocaleDateString()}</small>
          <p className="admin-submission-synopsis">{item.description}</p>
          <p>{[t(`catalog.statuses.${item.status}`), item.startYear, item.totalUnits != null && `${t("submissions.totalUnits")}: ${item.totalUnits}`, item.latestReleasedUnit != null && `${t("submissions.latestUnit")}: ${item.latestReleasedUnit}`].filter(Boolean).join(" · ")}</p>
          <div className="admin-submission-links">
            {item.referenceUrl && <a href={item.referenceUrl} target="_blank" rel="noopener noreferrer"><ExternalLink size={15}/>{t("submissions.reference")}</a>}
            {item.coverImage && <a href={item.coverImage} target="_blank" rel="noopener noreferrer"><ExternalLink size={15}/>{t("submissions.cover")}</a>}
          </div>
        </div>
        <div className="admin-submission-actions">
          <button type="button" className="primary" disabled={busy !== null || loading} onClick={() => review(item, "APPROVED")}><Check size={17}/>{t("submissions.approve")}</button>
          <button type="button" className="ghost" disabled={busy !== null || loading} onClick={() => review(item, "REJECTED")}><X size={17}/>{t("submissions.reject")}</button>
        </div>
      </article>)}</div>}
    {queue.totalPages > 1 && <div className="submission-pagination">
      <button className="ghost" disabled={loading || page === 0 || busy !== null} onClick={() => setPage(value => value - 1)}>{t("pagination.previous")}</button>
      <span>{page + 1} / {queue.totalPages}</span>
      <button className="ghost" disabled={loading || page + 1 >= queue.totalPages || busy !== null} onClick={() => setPage(value => value + 1)}>{t("pagination.next")}</button>
    </div>}
  </section>;
}
