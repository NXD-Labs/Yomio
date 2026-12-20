import { BookOpen, Search, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { useTracker } from "../../context/TrackerContext";
import { TrackingProgressForm } from "../TrackingProgressForm/TrackingProgressForm";
import { Notice } from "../Notice/Notice";
import { LoadingSkeleton } from "../LoadingSkeleton/LoadingSkeleton";
import "./TrackingEditorModal.css";

const CATALOG_TYPES = [
  ["", "common.all"],
  ["ANIME", "common.anime"],
  ["MANGA", "common.manga"],
  ["MANHWA", "common.manhwa"],
  ["MOVIE", "common.movie"]
];

export function TrackingEditorModal() {
  const { t } = useTranslation();
  const {
    form,
    editingId,
    editorOpen,
    closeEditor,
    loadCatalog,
    saveItem,
    status,
    clearStatus,
    loading
  } = useTracker();
  const navigate = useNavigate();
  const [query, setQuery] = useState("");
  const [type, setType] = useState("");
  const [results, setResults] = useState([]);
  const [catalogLoading, setCatalogLoading] = useState(false);
  const dialogRef = useRef(null);
  const queryRef = useRef(null);
  const statusRef = useRef(null);
  const searchGeneration = useRef(0);

  useEffect(() => {
    if (!editorOpen) return undefined;
    const dialog = dialogRef.current;
    const trigger = document.activeElement;
    dialog.showModal();
    if (editingId) statusRef.current?.focus();
    else queryRef.current?.focus();

    return () => {
      dialog.close();
      if (trigger?.isConnected) trigger.focus();
    };
  }, [editorOpen, editingId]);

  useEffect(() => {
    if (editorOpen && !editingId) {
      setQuery("");
      setType("");
      setResults([]);
      searchCatalog("", "");
    }
    return () => { searchGeneration.current += 1; };
  }, [editorOpen, editingId]);

  if (!editorOpen) {
    return null;
  }

  async function searchCatalog(searchTerm = query.trim(), mediaType = type) {
    const generation = ++searchGeneration.current;
    setCatalogLoading(true);
    const data = await loadCatalog(searchTerm, mediaType);
    if (generation !== searchGeneration.current) return;
    setResults(data);
    setCatalogLoading(false);
  }

  async function submitSearch(event) {
    event.preventDefault();
    await searchCatalog();
  }

  async function changeType(nextType) {
    setType(nextType);
    await searchCatalog(query.trim(), nextType);
  }

  function selectMedia(media) {
    closeEditor();
    navigate(`/catalog/${media.type.toLowerCase()}/${media.id}`, { state: { media } });
  }

  return (
    <dialog ref={dialogRef} className={editingId ? "registration-modal" : "tracking-modal"} aria-labelledby="tracking-modal-title" onCancel={(event) => {
      event.preventDefault();
      if (!editingId || !loading) closeEditor();
    }}>
        <header className={editingId ? "registration-modal-header" : "tracking-modal-header"}>
          <div>
            <span className="eyebrow">{editingId ? mediaTypeLabel(form.type, t) : t("modal.stepOne")}</span>
            <h2 id="tracking-modal-title">{editingId ? t("modal.editTitle") : t("modal.chooseTitle")}</h2>
            {editingId && <p>{form.title}</p>}
            {!editingId && <p className="modal-hint">{t("modal.chooseHint")}</p>}
          </div>
          <button type="button" className="icon-button" onClick={closeEditor} aria-label={t("common.close")} disabled={Boolean(editingId && loading)}>
            <X size={18} />
          </button>
        </header>

        {!editingId && (
          <section className="catalog-picker">
            <form noValidate className="catalog-picker-search" onSubmit={submitSearch}>
              <label htmlFor="tracking-catalog-query">{t("modal.searchCatalog")}</label>
              <div className="catalog-picker-row">
                <div className="catalog-picker-query">
                  <input id="tracking-catalog-query" ref={queryRef} value={query}
                    onChange={(event) => setQuery(event.target.value)} placeholder={t("modal.searchPlaceholder")} />
                  {query && <button type="button" className="icon-button" aria-label={t("modal.clearSearch")} onClick={() => {
                    setQuery("");
                    queryRef.current?.focus();
                    searchCatalog("", type);
                  }}><X size={16} aria-hidden="true" /></button>}
                </div>
                <button className="primary" type="submit" disabled={catalogLoading}>
                  <Search size={18} /> {t("common.search")}
                </button>
              </div>
            </form>

            <div className="segmented-control" role="group" aria-label={t("modal.catalogType")}>
              {CATALOG_TYPES.map(([filter, label]) => (
                <button key={filter} type="button" className={filter === type ? "active" : ""}
                  aria-pressed={filter === type} onClick={() => changeType(filter)}>
                  {t(label)}
                </button>
              ))}
            </div>

            <div className="catalog-picker-list">
              {catalogLoading && results.length === 0 ? (
                <LoadingSkeleton variant="list" count={4} label={t("common.loading")} />
              ) : results.length === 0 ? (
                <div className="empty compact">
                  <BookOpen size={28} />
                  <p>{t("modal.emptyCatalog")}</p>
                </div>
              ) : (
                results.map((media) => (
                  <button
                    type="button"
                    className={`catalog-picker-item ${form.title === (media.titleLocalized || media.title) ? "selected" : ""}`}
                    key={media.id}
                    onClick={() => selectMedia(media)}
                  >
                    <span className="catalog-picker-cover">
                      {media.coverImage && <img src={media.coverImage} alt={`Portada de ${media.titleLocalized || media.title}`} />}
                    </span>
                    <span>
                      <strong>{media.titleLocalized || media.title}</strong>
                      <small>
                        {mediaTypeLabel(media.type, t)}
                        {buildTotal(media, t)}
                      </small>
                    </span>
                  </button>
                ))
              )}
            </div>
            <Notice message={status} onClose={clearStatus} />
          </section>
        )}

        {editingId && <TrackingProgressForm onSave={saveItem} onClose={closeEditor} editing statusRef={statusRef}
          onDetails={form.catalogMediaId ? () => {
            closeEditor();
            navigate(`/catalog/${form.type.toLowerCase()}/${form.catalogMediaId}`);
          } : undefined} />}
    </dialog>
  );
}

function buildTotal(media, t) {
  if (media.type === "MOVIE") return "";
  const video = media.type === "ANIME";
  const total = video ? media.episodes : media.chapters;
  return total ? ` - ${total} ${video ? t("common.episodesShort") : t("common.chaptersShort")}` : "";
}

function mediaTypeLabel(type, t) {
  if (type === "ANIME") return t("common.anime");
  if (type === "MOVIE") return t("common.movie");
  if (type === "MANHWA") return t("common.manhwa");
  return t("common.manga");
}
