import { useEffect, useState } from "react";
import { useAuth } from "../context/AuthContext";
import { useTracker } from "../context/TrackerContext";
import { apiRequest } from "../services/api";

function wait(ms, signal) {
  return new Promise(resolve => {
    if (signal.aborted) { resolve(); return; }
    function done() {
      window.clearTimeout(timer);
      signal.removeEventListener("abort", done);
      resolve();
    }
    const timer = window.setTimeout(done, ms);
    signal.addEventListener("abort", done, { once: true });
  });
}

export function useRecommendations(filters = {}, debounceMs = 0) {
  const { token } = useAuth();
  const { recommendationRevision } = useTracker();
  const [retryVersion, setRetryVersion] = useState(0);
  const [state, setState] = useState({ items: [], loading: true, pending: false, error: null, token: null, query: "", revision: 0 });
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== "" && value !== null && value !== undefined && value !== false) params.set(key, String(value));
  });
  const query = params.toString();

  useEffect(() => {
    if (!token) {
      setState({ items: [], loading: false, pending: false, error: null, token: null, query: "", revision: 0 });
      return undefined;
    }
    const controller = new AbortController();
    const { signal } = controller;
    setState({ items: [], loading: true, pending: false, error: null, token, query, revision: recommendationRevision });

    async function fetchRecommendations() {
      if (debounceMs) await wait(debounceMs, signal);
      try {
        // A normal request waits for the worker. Only HTTP 202 receives a small, bounded retry budget.
        for (let attempt = 0; attempt < 3 && !signal.aborted; attempt++) {
          const response = await apiRequest(`/api/recommendations?${query}`, { signal, returnStatus: true }, token);
          if (signal.aborted) return;
          if (response.status !== 202) {
            const items = response.data.map(item => ({
              ...item.media, recommendationExplanation: item.explanation,
              recommendationReason: item.reason, matchScore: item.matchScore
            }));
            setState({ items, loading: false, pending: false, error: null, token, query, revision: recommendationRevision });
            return;
          }
          if (attempt < 2) await wait(Math.max(4, Number(response.retryAfter) || 4) * 1000 * (attempt + 1), signal);
        }
        if (!signal.aborted) setState({ items: [], loading: false, pending: true, error: null, token, query, revision: recommendationRevision });
      } catch (error) {
        if (!signal.aborted) setState({ items: [], loading: false, pending: false, error: error.message, token, query, revision: recommendationRevision });
      }
    }
    fetchRecommendations();
    return () => controller.abort();
  }, [token, query, recommendationRevision, retryVersion, debounceMs]);

  const visible = state.token === token && state.query === query && state.revision === recommendationRevision ? state : { items: [], loading: Boolean(token), pending: false, error: null };
  return { ...visible, retry: () => setRetryVersion(previous => previous + 1) };
}
