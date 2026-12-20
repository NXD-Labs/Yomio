import { Save, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { CatalogSubmissionFields, submissionFormFrom, submissionPayload } from "../../components/CatalogSubmissionFields/CatalogSubmissionFields";
import { apiRequest } from "../../services/api";

export function AdminCatalogReviewDialog({ action, token, onClose, onSaved, onRefresh }) {
  const { t } = useTranslation();
  const { item, mode } = action;
  const editing = mode === "edit";
  const [form, setForm] = useState(() => submissionFormFrom(item));
  const [reason, setReason] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const dialogRef = useRef(null);

  useEffect(() => {
    const dialog = dialogRef.current;
    const trigger = document.activeElement;
    dialog.showModal();
    dialog.querySelector(editing ? "input" : "textarea")?.focus();
    return () => {
      dialog.close();
      if (trigger?.isConnected) trigger.focus();
    };
  }, [editing]);

  function field(name, value) {
    setForm(previous => ({ ...previous, [name]: value }));
    setError("");
  }

  async function submit(event) {
    event.preventDefault();
    if (saving || (editing ? !form.title.trim() || !form.description.trim() : !reason.trim())) return;
    setSaving(true);
    setError("");
    try {
      const path = `/api/admin/catalog-submissions/${item.id}`;
      const updated = await apiRequest(editing ? `${path}?version=${item.version}` : `${path}/review`, {
        method: editing ? "PUT" : "PATCH",
        body: JSON.stringify(editing ? submissionPayload(form) : {
          decision: "REJECTED", rejectionReason: reason.trim(), version: item.version
        })
      }, token);
      onSaved(updated);
    } catch (requestError) {
      setError(requestError.message);
      setSaving(false);
      onRefresh();
    }
  }

  return <dialog ref={dialogRef} className="admin-user-dialog admin-catalog-dialog" aria-labelledby="admin-catalog-dialog-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose(); }}>
    <header className="admin-dialog-header">
      <div>
        <span className="eyebrow">{t("submissions.community")}</span>
        <h2 id="admin-catalog-dialog-title">{t(editing ? "submissions.editTitle" : "submissions.rejectTitle")}</h2>
        <p>{item.title} · {t("submissions.addedBy", { username: item.username })}</p>
      </div>
      <button type="button" className="icon-button" disabled={saving} onClick={onClose} aria-label={t("common.close")}><X size={19}/></button>
    </header>
    <form className="admin-dialog-body" onSubmit={submit}>
      <fieldset className="admin-catalog-fields" disabled={saving}>
        {editing ? <CatalogSubmissionFields form={form} field={field} /> : <>
          <label>{t("submissions.rejectionReason")}
            <textarea required maxLength={1000} rows={5} value={reason} onChange={event => { setReason(event.target.value); setError(""); }}
              placeholder={t("submissions.rejectionPlaceholder")} />
          </label>
          <p className="admin-role-help">{t("submissions.rejectionHint")}</p>
        </>}
      </fieldset>
      {error && <div className="admin-dialog-feedback error" role="alert">{error}</div>}
      <div className="admin-dialog-actions">
        <button type="button" className="ghost" onClick={onClose} disabled={saving}>{t("common.cancel")}</button>
        <button type="submit" className={editing ? "primary" : "danger-action"}
          disabled={saving || (editing ? !form.title.trim() || !form.description.trim() : !reason.trim())}>
          {editing ? <Save size={17}/> : <X size={17}/>}
          {t(editing ? "submissions.saveChanges" : "submissions.confirmRejection")}
        </button>
      </div>
    </form>
  </dialog>;
}
