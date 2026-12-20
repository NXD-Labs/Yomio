import { createContext, useContext, useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest, readReleaseStream } from "../services/api";
import { trackEvent } from "../services/analytics";
import { useAuth } from "./AuthContext";

export const emptyTrackForm = {
  catalogMediaId: null,
  latestReleasedUnit: null,
  catalogStatus: null,
  title: "",
  type: "ANIME",
  currentChapter: 0,
  totalChapters: "",
  readingStatus: "READING",
  score: "",
  finished: false,
  notes: "",
  favorite: false
};

const TrackerContext = createContext(null);

export function TrackerProvider({ children }) {
  const { t } = useTranslation();
  const { token, isAuthenticated, isAdmin } = useAuth();
  const [items, setItems] = useState([]);
  const [wishlistItems, setWishlistItems] = useState([]);
  const [form, setForm] = useState(emptyTrackForm);
  const [recommendationRevision, setRecommendationRevision] = useState(0);
  const [catalogSubmissionRevision, setCatalogSubmissionRevision] = useState(0);
  const [editingId, setEditingId] = useState(null);
  const [editorOpen, setEditorOpen] = useState(false);
  const [status, setStatus] = useState("");
  const [loading, setLoading] = useState(false);
  const [initialLoading, setInitialLoading] = useState(true);
  const trackingState = useRef({ items, wishlistItems, loading, initialLoading });
  trackingState.current = { items, wishlistItems, loading, initialLoading };
  const [releaseUpdates, setReleaseUpdates] = useState({ version: 0, ids: [], reconnect: false });

  useEffect(() => {
    if (!isAuthenticated || !token) return undefined;
    let active = true;
    let stream;
    let retryTimer;
    let refreshTimer;
    let hiddenTimer;
    let retryDelay = 30_000;
    let pendingIds = new Set();
    let refreshAll = false;
    let refreshing = false;
    const lifecycle = new AbortController();

    function queueRefresh(ids, reconnect = false) {
      if (!active) return;
      ids.forEach(id => pendingIds.add(id));
      refreshAll ||= reconnect;
      if (ids.length || reconnect) {
        setReleaseUpdates(previous => ({ version: previous.version + 1, ids, reconnect }));
      }
      if (!refreshing && refreshTimer === undefined) refreshTimer = window.setTimeout(flush, 500);
    }

    async function flush() {
      refreshTimer = undefined;
      if (!active) return;
      const current = trackingState.current;
      if (current.loading || current.initialLoading) {
        refreshTimer = window.setTimeout(flush, 1000);
        return;
      }
      const ids = pendingIds;
      const all = refreshAll;
      pendingIds = new Set();
      refreshAll = false;
      refreshing = true;
      const requests = [];
      let retryAfterMutation = false;
      const options = { signal: lifecycle.signal };
      if (all || current.items.some(item => ids.has(item.catalogMediaId))) {
        requests.push(apiRequest("/api/tracks", options, token).then(data => {
          if (active && !trackingState.current.loading && trackingState.current.items === current.items) setItems(data);
          else if (active) { refreshAll = true; retryAfterMutation = true; }
        }));
      }
      if (all || current.wishlistItems.some(item => ids.has(item.catalogMediaId))) {
        requests.push(apiRequest("/api/wishlist", options, token).then(data => {
          if (active && !trackingState.current.loading && trackingState.current.wishlistItems === current.wishlistItems) setWishlistItems(data);
          else if (active) { refreshAll = true; retryAfterMutation = true; }
        }));
      }
      try {
        const results = await Promise.allSettled(requests);
        if (active && results.some(result => result.status === "rejected")) {
          // Reconcile on the next release event or stream reconnection, without REST polling.
          refreshAll = true;
        }
      } finally {
        refreshing = false;
        if (active && (pendingIds.size || retryAfterMutation)) refreshTimer = window.setTimeout(flush, 500);
      }
    }

    function connect() {
      retryTimer = undefined;
      if (!active || document.hidden || stream) return;
      const connection = new AbortController();
      stream = connection;
      readReleaseStream(token, connection.signal, (event, data) => {
        if (!active || connection.signal.aborted) return;
        if (event === "ready") {
          retryDelay = 30_000;
          queueRefresh([], true);
          if (isAdmin) setCatalogSubmissionRevision(previous => previous + 1);
        } else if (event === "catalog-submissions-updated" && isAdmin) {
          setCatalogSubmissionRevision(previous => previous + 1);
        } else if (event === "release-updated") {
          try {
            const ids = JSON.parse(data);
            if (Array.isArray(ids)) queueRefresh(ids.filter(Number.isSafeInteger));
          } catch { /* An incomplete or malformed event is ignored. */ }
        }
      }).catch(() => {}).finally(() => {
        if (stream !== connection) return;
        stream = undefined;
        if (active && !document.hidden) {
          retryTimer = window.setTimeout(connect, retryDelay + Math.random() * 5000);
          retryDelay = Math.min(retryDelay * 2, 15 * 60_000);
        }
      });
    }

    function visibilityChanged() {
      window.clearTimeout(hiddenTimer);
      if (document.hidden) {
        window.clearTimeout(retryTimer);
        retryTimer = undefined;
        // Brief tab changes reuse the existing connection; idle background tabs eventually release it.
        hiddenTimer = window.setTimeout(() => {
          stream?.abort();
          stream = undefined;
        }, 60_000);
      } else {
        connect();
      }
    }

    document.addEventListener("visibilitychange", visibilityChanged);
    connect();
    return () => {
      active = false;
      lifecycle.abort();
      stream?.abort();
      window.clearTimeout(retryTimer);
      window.clearTimeout(refreshTimer);
      window.clearTimeout(hiddenTimer);
      document.removeEventListener("visibilitychange", visibilityChanged);
    };
  }, [isAuthenticated, token, isAdmin]);

  useEffect(() => {
    let active = true;
    if (isAuthenticated && token) {
      // Initial hydration is separate from mutation busy states so settled content is never replaced by a skeleton.
      setInitialLoading(true);
      Promise.all([loadItems(), loadWishlist()])
        .finally(() => { if (active) setInitialLoading(false); });
    } else {
      setItems([]);
      setWishlistItems([]);
      setInitialLoading(false);
    }
    return () => { active = false; };
  }, [isAuthenticated, token]);

  const stats = useMemo(() => {
    const anime = items.filter((item) => item.type === "ANIME");
    const manga = items.filter((item) => item.type === "MANGA");
    const manhwa = items.filter((item) => item.type === "MANHWA");
    const movies = items.filter((item) => item.type === "MOVIE");
    const finished = items.filter((item) => item.finished);
    const isInProgress = item => ["READING", "UP_TO_DATE"].includes(item.readingStatus);
    const inProgress = items.filter(isInProgress);
    const scored = items.filter((item) => item.score !== null && item.score !== undefined);
    const averageScore = scored.length
      ? (scored.reduce((total, item) => total + item.score, 0) / scored.length).toFixed(1)
      : "-";

    return {
      anime: anime.length,
      manga: manga.length,
      manhwa: manhwa.length,
      movies: movies.length,
      animeInProgress: anime.filter(isInProgress).length,
      mangaInProgress: manga.filter(isInProgress).length,
      manhwaInProgress: manhwa.filter(isInProgress).length,
      moviesInProgress: movies.filter(isInProgress).length,
      finished: finished.length,
      inProgress: inProgress.length,
      averageScore
    };
  }, [items]);

  function refreshRecommendations() {
    setRecommendationRevision(previous => previous + 1);
  }

  async function dismissRecommendation(mediaId) {
    try {
      await apiRequest(`/api/recommendations/${mediaId}/dismiss`, { method: "POST" }, token);
      refreshRecommendations();
      return true;
    } catch (error) {
      setStatus(error.message);
      return false;
    }
  }

  async function loadRecommendationPreferences() {
    try { return await apiRequest("/api/recommendations/preferences", {}, token); }
    catch (error) { setStatus(error.message); return { genres: [], formats: [] }; }
  }

  async function saveRecommendationPreferences(preferences) {
    try { const saved = await apiRequest("/api/recommendations/preferences", { method: "PUT", body: JSON.stringify(preferences) }, token); refreshRecommendations(); setStatus(t("recommendations.preferencesSaved")); return saved; }
    catch (error) { setStatus(error.message); return null; }
  }

  async function loadItems({ preserveStatus = false } = {}) {
    if (!token) {
      return;
    }

    setLoading(true);
    if (!preserveStatus) setStatus("");
    try {
      const data = await apiRequest("/api/tracks", {}, token);
      setItems(data);
    } catch (error) {
      setStatus(error.message);
    } finally {
      setLoading(false);
    }
  }

  async function loadWishlist() {
    if (!token) return [];
    try {
      const data = await apiRequest("/api/wishlist", {}, token);
      setWishlistItems(data);
      return data;
    } catch (error) {
      setStatus(error.message);
      return [];
    }
  }

  async function addToWishlist(mediaOrId, favorite = false) {
    const catalogMediaId = typeof mediaOrId === "object" ? mediaOrId.id : mediaOrId;
    setLoading(true);
    setStatus("");
    try {
      const saved = await apiRequest("/api/wishlist", { method: "POST", body: JSON.stringify({ catalogMediaId, favorite }) }, token);
      setWishlistItems((current) => [saved, ...current.filter((item) => item.id !== saved.id)]);
      setStatus(t("status.wishlistCreated"));
      await loadWishlist();
      refreshRecommendations();
      return true;
    } catch (error) {
      setStatus(error.message);
      return false;
    } finally {
      setLoading(false);
    }
  }

  async function startWishlistItem(id) {
    setLoading(true);
    setStatus("");
    try {
      const saved = await apiRequest(`/api/wishlist/${id}/start`, { method: "PATCH" }, token);
      setWishlistItems(current => current.filter(item => item.id !== id));
      setItems(current => [saved, ...current.filter(item => item.id !== saved.id)]);
      setStatus(t("status.wishlistStarted"));
      await Promise.all([loadWishlist(), loadItems({ preserveStatus: true })]);
      refreshRecommendations();
      return true;
    } catch (error) {
      setStatus(error.message);
      return false;
    } finally {
      setLoading(false);
    }
  }

  async function deleteWishlistItem(id) {
    setLoading(true);
    setStatus("");
    try {
      await apiRequest(`/api/wishlist/${id}`, { method: "DELETE" }, token);
      setStatus(t("status.wishlistDeleted"));
      await loadWishlist();
      refreshRecommendations();
    } catch (error) {
      setStatus(error.message);
    } finally {
      setLoading(false);
    }
  }

  async function loadCatalog(query = "", type = "") {
    if (!token) {
      return [];
    }

    if (!query && !type) {
      try {
        return await apiRequest("/api/catalog?limit=50&importMissing=false", {}, token);
      } catch (error) {
        setStatus(error.message);
        return [];
      }
    }

    const params = new URLSearchParams({
      limit: "50",
      importMissing: query && isAdmin ? "true" : "false"
    });
    if (query) {
      params.set("query", query);
    }
    if (type) {
      params.set("type", type);
    }

    try {
      const data = await apiRequest(`/api/catalog?${params.toString()}`, {}, token);
      return data;
    } catch (error) {
      setStatus(error.message);
      return [];
    }
  }

  async function loadCatalogPage(query = "", type = "", statusFilter = "", page = 0, size = 12) {
    if (!token) {
      return { items: [], page: 0, size, totalItems: 0, totalPages: 0 };
    }
    const params = new URLSearchParams({
      page: String(page),
      size: String(size),
      importMissing: query && page === 0 && isAdmin ? "true" : "false"
    });
    if (query) params.set("query", query);
    if (type) params.set("type", type);
    if (statusFilter) params.set("status", statusFilter);
    try {
      return await apiRequest(`/api/catalog/page?${params.toString()}`, {}, token);
    } catch (error) {
      setStatus(error.message);
      return { items: [], page: 0, size, totalItems: 0, totalPages: 0 };
    }
  }

  async function refreshCatalog(type = "") {
    if (!token || !isAdmin) {
      return false;
    }

    setLoading(true);
    setStatus("");
    try {
      const params = type ? `?type=${encodeURIComponent(type)}` : "";
      await apiRequest(`/api/catalog/refresh${params}`, { method: "POST" }, token);
      await loadCatalog();
      setStatus(t("status.catalogUpdated"));
      return true;
    } catch (error) {
      setStatus(error.message);
      return false;
    } finally {
      setLoading(false);
    }
  }

  async function saveItem(event) {
    event.preventDefault();
    setLoading(true);
    setStatus("");

    const payload = {
      ...form,
      currentChapter: Number(form.currentChapter),
      totalChapters: form.totalChapters === "" ? null : Number(form.totalChapters),
      finished: form.readingStatus === "COMPLETED",
      score: form.score !== "" ? Number(form.score) : null
    };

    try {
      const saved = await apiRequest(editingId ? `/api/tracks/${editingId}` : "/api/tracks", {
        method: editingId ? "PUT" : "POST",
        body: JSON.stringify(payload)
      }, token);
      setItems((current) => [saved, ...current.filter((item) => item.id !== saved.id)]);
      trackEvent(editingId ? "progress_updated" : "title_added");
      setForm(emptyTrackForm);
      setEditingId(null);
      setEditorOpen(false);
      setStatus(editingId ? t("status.updated") : t("status.created"));
      await loadItems({ preserveStatus: true });
      refreshRecommendations();
      return true;
    } catch (error) {
      setStatus(error.message);
      return false;
    } finally {
      setLoading(false);
    }
  }

  async function deleteItem(id) {
    setLoading(true);
    setStatus("");
    try {
      await apiRequest(`/api/tracks/${id}`, { method: "DELETE" }, token);
      setStatus(t("status.deleted"));
      await loadItems();
      refreshRecommendations();
    } catch (error) {
      setStatus(error.message);
    } finally {
      setLoading(false);
    }
  }

  function editItem(item) {
    setStatus("");
    setEditingId(item.id);
    setForm({
      catalogMediaId: item.catalogMediaId ?? null,
      latestReleasedUnit: item.latestReleasedUnit ?? null,
      catalogStatus: item.catalogStatus ?? null,
      title: item.title,
      type: item.type,
      currentChapter: item.currentChapter,
      totalChapters: item.totalChapters ?? "",
      readingStatus: item.readingStatus ?? (item.finished ? "COMPLETED" : "READING"),
      score: item.score ?? "",
      finished: item.finished,
      notes: item.notes ?? "",
      favorite: item.favorite ?? false
    });
    setEditorOpen(true);
  }

  function fillFormFromCatalog(media) {
    setEditingId(null);
    setForm({
      catalogMediaId: media.id,
      latestReleasedUnit: media.latestReleasedUnit ?? null,
      catalogStatus: media.status ?? null,
      title: media.titleLocalized || media.title,
      type: media.type,
      currentChapter: 0,
      totalChapters: media.type === "ANIME" || media.type === "MOVIE" ? media.episodes ?? "" : media.chapters ?? "",
      readingStatus: "READING",
      score: "",
      finished: false,
      notes: "",
      favorite: false
    });
    setEditorOpen(true);
  }

  function truncate(value, maxLength) {
    return value.length > maxLength ? value.slice(0, maxLength) : value;
  }

  function resetForm() {
    setEditingId(null);
    setForm(emptyTrackForm);
  }

  function openNewTracking() {
    resetForm();
    setEditorOpen(true);
  }

  function closeEditor() {
    setEditorOpen(false);
    resetForm();
  }

  function clearStatus() {
    setStatus("");
  }

  const value = useMemo(() => ({
    items,
    wishlistItems,
    stats,
    recommendationRevision,
    catalogSubmissionRevision,
    form,
    setForm,
    editingId,
    editorOpen,
    setEditorOpen,
    status,
    clearStatus,
    loading,
    initialLoading,
    releaseUpdates,
    loadItems,
    loadWishlist,
    addToWishlist,
    startWishlistItem,
    deleteWishlistItem,
    loadCatalog,
    loadCatalogPage,
    refreshCatalog,
    dismissRecommendation,
    loadRecommendationPreferences,
    saveRecommendationPreferences,
    saveItem,
    deleteItem,
    editItem,
    fillFormFromCatalog,
    openNewTracking,
    closeEditor,
    resetForm
  }), [items, wishlistItems, stats, recommendationRevision, catalogSubmissionRevision, form, editingId, editorOpen, status, loading, initialLoading, releaseUpdates, isAdmin, token, t]);

  return <TrackerContext.Provider value={value}>{children}</TrackerContext.Provider>;
}

export function useTracker() {
  const context = useContext(TrackerContext);
  if (!context) {
    throw new Error("useTracker must be used inside TrackerProvider");
  }
  return context;
}
