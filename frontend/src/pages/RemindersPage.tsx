import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { EmptyState, ErrorState, Loading, StatusBadge } from '../components/ui';
import { formatDate } from '../format';
import type { ReminderItem, RemindersResponse } from '../types';

function dueLabel(item: ReminderItem): string {
  if (item.followUpDate == null) return 'No follow-up date set';
  const days = item.daysUntilFollowUp;
  const when =
    days == null
      ? ''
      : days < 0
        ? ` (${-days} day${days === -1 ? '' : 's'} overdue)`
        : days === 0
          ? ' (due today)'
          : ` (in ${days} day${days === 1 ? '' : 's'})`;
  return `Follow up ${formatDate(item.followUpDate)}${when}`;
}

function ReminderList({ items }: { items: ReminderItem[] }) {
  return (
    <ul className="app-list">
      {items.map((item) => (
        <li key={item.id}>
          <div className="app-summary">
            <div className="app-summary-head">
              <Link to={`/applications/${item.id}/edit`} className="app-company">
                {item.company}
              </Link>
              <StatusBadge status={item.status} />
            </div>
            <p className="app-role">{item.role}</p>
            <p className="app-meta">
              <span className={item.daysUntilFollowUp != null && item.daysUntilFollowUp <= 0 ? 'due' : undefined}>
                {dueLabel(item)}
              </span>
            </p>
            <p className="reminder-action">{item.suggestedAction}</p>
          </div>
        </li>
      ))}
    </ul>
  );
}

function GroupSection({
  title,
  count,
  items,
  emptyText,
}: {
  title: string;
  count: number;
  items: ReminderItem[];
  emptyText: string;
}) {
  const headingId = `reminders-${title.toLowerCase().replace(/[^a-z]+/g, '-')}`;
  return (
    <section className="card" aria-labelledby={headingId}>
      <h2 id={headingId}>
        {title} ({count})
      </h2>
      {count === 0 ? (
        <p className="muted">{emptyText}</p>
      ) : (
        <>
          <ReminderList items={items} />
          {count > items.length && (
            <p className="muted">
              Showing {items.length} of {count} — the digest caps each group; see{' '}
              <Link to="/applications">all applications</Link> for the rest.
            </p>
          )}
        </>
      )}
    </section>
  );
}

/**
 * Reminders digest from GET /api/applications/reminders: overdue / due
 * today / next 7 days follow-ups, stale applications, interview stage,
 * and the backend's rule-based suggested actions. Nothing is emailed —
 * the digest only reports (the backend note says so on the page).
 */
export function RemindersPage() {
  const [reminders, setReminders] = useState<RemindersResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setReminders(await api.reminders());
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) return <Loading label="Loading reminders…" />;
  if (error || !reminders) return <ErrorState error={error} onRetry={() => void load()} />;

  const allClear =
    reminders.overdueCount === 0 &&
    reminders.dueTodayCount === 0 &&
    reminders.dueNext7DaysCount === 0 &&
    reminders.staleCount === 0 &&
    reminders.interviewStageCount === 0;

  return (
    <>
      <div className="page-head">
        <h1>Reminders</h1>
        <Link to="/applications" className="button button-secondary">
          All applications
        </Link>
      </div>

      <section className="card" aria-labelledby="suggested-title">
        <h2 id="suggested-title">Suggested actions</h2>
        {allClear ? (
          <EmptyState title="All clear">
            <p className="muted">{reminders.suggestedActions[0]}</p>
          </EmptyState>
        ) : (
          <ul className="suggested-actions">
            {reminders.suggestedActions.map((action) => (
              <li key={action}>{action}</li>
            ))}
          </ul>
        )}
        <p className="muted">{reminders.note}</p>
      </section>

      <GroupSection
        title="Overdue follow-ups"
        count={reminders.overdueCount}
        items={reminders.overdue}
        emptyText="No overdue follow-ups."
      />
      <GroupSection
        title="Due today"
        count={reminders.dueTodayCount}
        items={reminders.dueToday}
        emptyText="Nothing due today."
      />
      <GroupSection
        title="Due in the next 7 days"
        count={reminders.dueNext7DaysCount}
        items={reminders.dueNext7Days}
        emptyText="No follow-ups scheduled in the next 7 days."
      />
      <GroupSection
        title="At interview stage"
        count={reminders.interviewStageCount}
        items={reminders.interviewStage}
        emptyText="Nothing at interview stage right now."
      />

      <section className="card" aria-labelledby="stale-title">
        <h2 id="stale-title">Stale applications ({reminders.staleCount})</h2>
        {reminders.staleCount === 0 ? (
          <p className="muted">No active application has gone 14+ days without an update.</p>
        ) : (
          <ul className="app-list">
            {reminders.stale.map((item) => (
              <li key={item.id}>
                <div className="app-summary">
                  <div className="app-summary-head">
                    <Link to={`/applications/${item.id}/edit`} className="app-company">
                      {item.company}
                    </Link>
                    <StatusBadge status={item.status} />
                  </div>
                  <p className="app-role">{item.role}</p>
                  <p className="app-meta">
                    <span>No update in {item.daysSinceUpdate} days</span>
                  </p>
                  <p className="reminder-action">{item.suggestedAction}</p>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
