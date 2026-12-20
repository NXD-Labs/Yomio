import { FilterX, Search } from "lucide-react";
import { useTranslation } from "react-i18next";
import "./ListFilters.css";

export function ListFilters({ label, query, onQueryChange, queryLabel, fields = [], onClear, onSubmit, disabled = false, applied = false }) {
  const { t } = useTranslation();
  const active = applied || Boolean(query) || fields.some(field => Boolean(field.value));
  return (
    <form className="list-filters" role="search" aria-label={label} onSubmit={event => {
      event.preventDefault();
      onSubmit?.();
    }}>
      {onQueryChange && <label className="list-filter-query">
        <span>{queryLabel || t("filters.searchTitle")}</span>
        <span className="list-filter-input">
          <Search size={16} aria-hidden="true" />
          <input type="search" maxLength={180} value={query} onChange={event => onQueryChange(event.target.value)} />
        </span>
      </label>}
      {fields.map(field => <label key={field.key}>
        <span>{field.label}</span>
        <select value={field.value} onChange={event => field.onChange(event.target.value)}>
          {field.options.map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
      </label>)}
      <div className="list-filter-actions">
        {onSubmit && <button className="primary" type="submit" disabled={disabled}>{t("common.search")}</button>}
        {active && <button className="ghost" type="button" onClick={onClear} disabled={disabled}><FilterX size={15}/>{t("filters.clear")}</button>}
      </div>
    </form>
  );
}

export function mediaTypeOptions(t) {
  return [["", t("common.all")], ...["ANIME", "MANGA", "MANHWA", "MOVIE"].map(type => [type, t(`common.${type.toLowerCase()}`)])];
}
