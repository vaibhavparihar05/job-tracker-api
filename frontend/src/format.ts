import { CLOSED_STATUSES, type JobApplication } from './types';

/** Local (not UTC) today as yyyy-mm-dd, matching the backend's LocalDate.now(). */
export function todayIso(now = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** ISO Instant (e.g. status-history changedAt) as a local date + time. */
export function formatDateTime(iso: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString(undefined, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export function formatDate(iso: string | null): string {
  if (!iso) return '—';
  const date = new Date(`${iso}T00:00:00`);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}

/** The API stores salary as a plain number with no currency, so show it plainly. */
export function formatSalary(min: number | null, max: number | null): string | null {
  const fmt = (n: number) => n.toLocaleString(undefined, { maximumFractionDigits: 2 });
  if (min != null && max != null) return min === max ? fmt(min) : `${fmt(min)} – ${fmt(max)}`;
  if (min != null) return `from ${fmt(min)}`;
  if (max != null) return `up to ${fmt(max)}`;
  return null;
}

/**
 * Same rule as the backend stats query: follow-up date reached (today or
 * earlier) and the application is not in a closed status.
 */
export function isFollowUpDue(app: JobApplication, today = todayIso()): boolean {
  return (
    app.followUpDate != null && app.followUpDate <= today && !CLOSED_STATUSES.has(app.status)
  );
}

export function isFollowUpUpcoming(
  app: JobApplication,
  today = todayIso(),
  withinDays = 14,
): boolean {
  if (!app.followUpDate || CLOSED_STATUSES.has(app.status)) return false;
  const horizon = new Date(`${today}T00:00:00`);
  horizon.setDate(horizon.getDate() + withinDays);
  return app.followUpDate > today && app.followUpDate <= todayIso(horizon);
}
