function normalize(value) {
  return String(value ?? "").normalize("NFD").replace(/\p{Diacritic}/gu, "").toLowerCase();
}

export function textMatches(query, ...values) {
  const term = normalize(query).trim();
  if (!term) return true;
  return values.some(value => normalize(value).includes(term));
}

export function mediaMatches(item, query = "", type = "") {
  return (!type || item.type === type) && textMatches(query, item.title, item.titleLocalized,
    item.titleEnglish, item.titleNative, ...(Array.isArray(item.aliases) ? item.aliases : [item.aliases]));
}
