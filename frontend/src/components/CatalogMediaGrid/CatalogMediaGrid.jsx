import { Bookmark, ChevronDown, CircleCheck, FilePlus2, Plus, RefreshCw, Search, SlidersHorizontal, X } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { useTracker } from "../../context/TrackerContext";
import { Notice } from "../Notice/Notice";
import { CatalogPagination } from "../CatalogPagination/CatalogPagination";
import { LoadingSkeleton } from "../LoadingSkeleton/LoadingSkeleton";
import "./CatalogMediaGrid.css";

export function CatalogMediaGrid({ type }) {
  const { t } = useTranslation();
  const location = useLocation();
  const savedView = location.state?.catalogView;
  const searchTerm = savedView?.query ?? "";
  const statusFilter = savedView?.status ?? "";
  const page = savedView?.page ?? 0;
  const [query, setQuery] = useState(searchTerm);
  const [pageData, setPageData] = useState({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 });
  const [catalogLoading, setCatalogLoading] = useState(false);
  const [columns, setColumns] = useState(0);
  const gridRef = useRef(null);
  const searchInputRef = useRef(null);
  const catalogRequestRef = useRef(0);
  const { token, isAdmin } = useAuth();
  const { items, wishlistItems, loadCatalogPage, refreshCatalog, status, clearStatus, loading } = useTracker();
  const navigate = useNavigate();
  const title = mediaTypeLabel(type, t).toLowerCase();
  const size = savedView?.size ?? Math.min(columns * 2, 50);
  const listByMediaId = useMemo(() => {
    const lists = new Map();
    for (const item of wishlistItems) {
      if (item.catalogMediaId != null) lists.set(item.catalogMediaId, "pending");
    }
    for (const item of items) {
      if (item.catalogMediaId != null) lists.set(item.catalogMediaId, "tracking");
    }
    return lists;
  }, [items, wishlistItems]);

  useEffect(() => {
    setQuery(searchTerm);
  }, [type, searchTerm]);

  useEffect(() => {
    if (token && size > 0) {
      loadTypeCatalog(searchTerm, statusFilter, page, size);
    }
    return () => { catalogRequestRef.current += 1; };
  }, [type, token, searchTerm, statusFilter, page, size]);

  useEffect(() => {
    if (!gridRef.current) return undefined;
    const observer = new ResizeObserver(([entry]) => {
      const nextColumns = getComputedStyle(entry.target).gridTemplateColumns.split(" ").length;
      setColumns((current) => current === nextColumns ? current : nextColumns);
    });
    observer.observe(gridRef.current);
    return () => observer.disconnect();
  }, []);

  const sizeOptions = useMemo(() => {
    const visibleColumns = Math.max(columns, 1);
    const options = [2, 3, 4].map((rows) => visibleColumns * rows).filter((value) => value <= 50);
    if (size > 0 && !options.includes(size)) options.push(size);
    return options.length ? options.sort((a, b) => a - b) : [50];
  }, [columns, size]);

  async function loadTypeCatalog(searchTerm, status, page, size) {
    const requestId = catalogRequestRef.current + 1;
    catalogRequestRef.current = requestId;
    setCatalogLoading(true);
    const data = await loadCatalogPage(searchTerm, type, status, page, size);
    if (requestId === catalogRequestRef.current) {
      setPageData(data);
      setCatalogLoading(false);
    }
  }

  function changeView(nextQuery, nextStatus, nextPage = 0, nextSize = size || pageData.size) {
    if (nextQuery === searchTerm && nextStatus === statusFilter && nextPage === page && nextSize === size) {
      return loadTypeCatalog(nextQuery, nextStatus, nextPage, nextSize);
    }
    navigate(location.pathname, {
      replace: true,
      state: { catalogView: { query: nextQuery, status: nextStatus, page: nextPage, size: nextSize } }
    });
  }

  function submitSearch(event) {
    event.preventDefault();
    changeView(query.trim(), statusFilter);
  }

  async function refreshFromProvider() {
    const requestId = catalogRequestRef.current;
    await refreshCatalog(type);
    if (requestId === catalogRequestRef.current) {
      changeView(query.trim(), statusFilter);
    }
  }

  function clearSearch() {
    setQuery("");
    searchInputRef.current?.focus();
    changeView("", statusFilter);
  }

  function useMedia(media) {
    navigate(`/catalog/${type.toLowerCase()}/${media.id}`, { state: { media, fromCatalog: true } });
  }

  return (
    <div className="catalog-page">
      <section className="panel catalog-toolbar">
        <form noValidate className="catalog-search" onSubmit={submitSearch}>
          <label>
            <span className="catalog-field-label"><Search size={14} aria-hidden="true" />{t("catalog.search", { type: title })}</span>
            <div className="catalog-search-row">
              <div className="catalog-search-field">
                <input
                  ref={searchInputRef}
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  placeholder={type === "ANIME" ? t("catalog.animePlaceholder") : type === "MOVIE" ? t("catalog.moviePlaceholder") : type === "MANHWA" ? t("catalog.manhwaPlaceholder") : t("catalog.mangaPlaceholder")}
                />
                {query && (
                  <button type="button" className="catalog-search-clear" onClick={clearSearch} aria-label={t("catalog.clearSearch")}>
                    <X size={16} aria-hidden="true" />
                  </button>
                )}
              </div>
              <button className="primary" disabled={catalogLoading}>
                <Search size={18} /> {t("common.search")}
              </button>
            </div>
          </label>
        </form>
        <label className="catalog-status-filter">
          <span className="catalog-field-label"><SlidersHorizontal size={14} aria-hidden="true" />{t("catalog.filterStatus")}</span>
          <span className="catalog-select-shell">
            <select value={statusFilter} onChange={(event) => {
              const nextStatus = event.target.value;
              changeView(query.trim(), nextStatus);
            }} disabled={catalogLoading}>
              <option value="">{t("catalog.allStatuses")}</option>
              {["RELEASING", "FINISHED", "NOT_YET_RELEASED", "CANCELLED", "HIATUS"].map((value) => (
                <option key={value} value={value}>{t(`catalog.statuses.${value}`)}</option>
              ))}
            </select>
            <ChevronDown size={17} aria-hidden="true" />
          </span>
        </label>
        {isAdmin && (
          <button className="ghost" onClick={refreshFromProvider} disabled={loading || catalogLoading}>
            <RefreshCw size={18} /> {t("catalog.refreshAnilist")}
          </button>
        )}
      </section>

      <div className="catalog-submission-invite">
        <p>{t("submissions.catalogHint")}</p>
        <Link className="ghost" to="/catalog/submit" state={{ type }}><FilePlus2 size={17} /> {t("submissions.nav")}</Link>
      </div>
      <Notice message={status} onClose={clearStatus} />

      <section className="catalog-grid" ref={gridRef}>
        {catalogLoading && pageData.items.length === 0 ? (
          <LoadingSkeleton variant="media-grid" count={pageData.size} label={t("common.loading")} />
        ) : pageData.items.length === 0 ? (
          <div className="empty">
            <Search size={34} />
            <p>{t("catalog.empty")}</p>
          </div>
        ) : (
          pageData.items.map((media) => {
            const list = listByMediaId.get(media.id);
            return (
              <article className={`catalog-card${media.coverImage ? "" : " catalog-card-no-cover"}`} key={media.id}>
                <div className="catalog-card-cover">
                  {media.coverImage
                    ? <img src={media.coverImage} alt="" referrerPolicy="no-referrer" />
                    : <div className="catalog-card-placeholder" aria-hidden="true" />}
                  {list && (
                    <span className={`catalog-list-marker catalog-list-marker--${list}`}>
                      {list === "tracking" ? <CircleCheck size={14} aria-hidden="true" /> : <Bookmark size={14} aria-hidden="true" />}
                      {t(`catalog.listMarker.${list}`)}
                    </span>
                  )}
                </div>
                <div className="catalog-card-body">
                  <span className="pill">{mediaTypeLabel(media.type, t)}</span>
                  <h3>{media.titleLocalized || media.title}</h3>
                  {media.titleLocalized && media.titleLocalized !== media.title && <small>{media.title}</small>}
                  <p>{buildDetail(media, t)}</p>
                  {media.genres?.length > 0 && <small>{media.genres.slice(0, 4).map(genre => t(`genres.${genre}`, { defaultValue: genre })).join(" / ")}</small>}
                  {media.addedBy && <small className="catalog-contributor">{t("submissions.addedBy", { username: media.addedBy })}</small>}
                  <button className="primary catalog-detail-button" onClick={() => useMedia(media)} disabled={catalogLoading}>
                    <Plus size={14} /> {t("catalog.viewDetails")}
                  </button>
                </div>
              </article>
            );
          })
        )}
      </section>
      <CatalogPagination
        page={pageData.page}
        size={pageData.size}
        sizeOptions={sizeOptions}
        totalItems={pageData.totalItems}
        totalPages={pageData.totalPages}
        disabled={catalogLoading}
        onPageChange={(nextPage) => changeView(searchTerm, statusFilter, nextPage)}
        onSizeChange={(nextSize) => changeView(searchTerm, statusFilter, 0, nextSize)}
      />
    </div>
  );
}

function mediaTypeLabel(type, t) {
  if (type === "ANIME") return t("common.anime");
  if (type === "MOVIE") return t("common.movie");
  if (type === "MANHWA") return t("common.manhwa");
  return t("common.manga");
}

function buildDetail(media, t) {
  const year = media.seasonYear || media.startYear;
  const video = media.type === "ANIME" || media.type === "MOVIE";
  const total = video ? media.episodes : media.chapters;
  const latest = media.latestReleasedUnit;
  const parts = [
    year,
    total ? `${total} ${video ? t("common.episodesShort") : t("common.chaptersShort")}` : latest != null ? `Último publicado: ${latest}` : null,
    media.averageScore ? `${media.averageScore}/100` : null
  ].filter(Boolean);
  return parts.length ? parts.join(" - ") : (media.status ? t(`catalog.statuses.${media.status}`, { defaultValue: media.status }) : t("common.anilistCatalog"));
}
