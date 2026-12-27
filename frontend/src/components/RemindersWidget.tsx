import { Link } from 'react-router-dom';
import { formatDate } from '../format';
import type { RemindersResponse } from '../types';
import { StatusBadge } from './ui';

/**
 * Dashboard summary of the backend reminders digest: counts per group, the
 * top suggested action, and the most urgent items. Full detail lives on
 * the /reminders page.
 */
export function RemindersWidget({ reminders }: { reminders: RemindersResponse }) {
  const urgent = [...reminders.overdue, ...reminders.dueToday].slice(0, 3);
  const nothingDue =
    reminders.overdueCount === 0 &&
    reminders.dueTodayCount === 0 &&
    reminders.dueNext7DaysCount === 0 &&
    reminders.staleCount === 0 &&
    reminders.interviewStageCount === 0;

  return (
    <section className="card" aria-labelledby="reminders-widget-title">
      <div className="section-head">
        <h2 id="reminders-widget-title">Reminders</h2>
        <Link to="/reminders">View digest</Link>
      </div>
      {nothingDue ? (
        <p className="muted">Nothing needs attention right now.</p>
      ) : (
        <>
          <ul className="reminder-counts">
            <li>
              <strong>{reminders.overdueCount}</strong> overdue
            </li>
            <li>
              <strong>{reminders.dueTodayCount}</strong> due today
            </li>
            <li>
              <strong>{reminders.dueNext7DaysCount}</strong> in next 7 days
            </li>
            <li>
              <strong>{reminders.interviewStageCount}</strong> at interview
            </li>
            <li>
              <strong>{reminders.staleCount}</strong> stale
            </li>
          </ul>
          {reminders.suggestedActions[0] && (
            <p className="reminder-action">{reminders.suggestedActions[0]}</p>
          )}
          {urgent.length > 0 && (
            <ul className="app-list">
              {urgent.map((item) => (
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
                      <span className="due">
                        Follow up {formatDate(item.followUpDate)}
                        {item.daysUntilFollowUp != null && item.daysUntilFollowUp < 0
                          ? ` (${-item.daysUntilFollowUp} day${item.daysUntilFollowUp === -1 ? '' : 's'} overdue)`
                          : ' (due today)'}
                      </span>
                    </p>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}
