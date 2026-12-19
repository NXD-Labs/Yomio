import { Link } from "react-router-dom";

export function StatCard({ icon: Icon, label, value, detail, to }) {
  const Element = to ? Link : "article";
  return (
    <Element className={`stat-card${to ? " stat-card-link" : ""}`} to={to}>
      <div className="stat-icon">
        <Icon size={20} />
      </div>
      <span>{label}</span>
      <strong>{value}</strong>
      <small>{detail}</small>
    </Element>
  );
}
