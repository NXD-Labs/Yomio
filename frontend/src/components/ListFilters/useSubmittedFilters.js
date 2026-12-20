import { useState } from "react";

export function useSubmittedFilters(initial) {
  const [draft, setDraft] = useState(initial);
  const [applied, setApplied] = useState(initial);
  const params = new URLSearchParams(Object.entries(applied).filter(([, value]) => value !== ""));

  return {
    draft,
    applied: Object.values(applied).some(value => value !== ""),
    queryString: params.toString(),
    change: (key, value) => setDraft(previous => ({ ...previous, [key]: value })),
    apply: () => setApplied({ ...draft, query: draft.query.trim() }),
    clear: () => { setDraft(initial); setApplied(initial); }
  };
}
