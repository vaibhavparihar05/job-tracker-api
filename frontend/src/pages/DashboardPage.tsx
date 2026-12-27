import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { RemindersWidget } from '../components/RemindersWidget';
import { ApplicationSummary, EmptyState, ErrorState, Loading } from '../components/ui';
import {
  STATUSES,
  STATUS_LABELS,
  type JobApplication,
  type RemindersResponse,
  type StatsResponse,
} from '../types';

export function DashboardPage() {
  const [stats, setStats] = useState<StatsResponse | null>(null);
  const [recent, setRecent] = useState<JobApplication[]>([]);
  const [reminders, setReminders] = useState<RemindersResponse | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [statsResult, recentResult] = await Promise.all([
        api.stats(),
        api.listApplications({ page: 0, size: 5, sort: 'appliedDate,desc' }),
      ]);
      setStats(statsResult);
      setRecent(recentResult.content);
      // The reminders widget loads independently: if the digest call fails,
      // the dashboard still shows stats instead of an error page.
      try {
        setReminders(await api.reminders());
      } catch {
        setReminders(null);
      }
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) return <Loading label="Loading your dashboard…" />;
  if (error || !stats) return <ErrorState error={error} onRetry={() => void load()} />;

  const maxCount = Math.max(1, ...STATUSES.map((s) => stats.byStatus[s] ?? 0));
  const active =
    (stats.byStatus.APPLIED ?? 0) + (stats.byStatus.SCREENING ?? 0) + (stats.byStatus.INTERVIEW ?? 0);

  return (
    <>
      <div className="page-head">
        <h1>Dashboard</h1>
        <Link to="/applications/new" className="button button-primary">
          Add application
        </Link>
      </div>

      <section className="stat-grid" aria-label="Summary">
        <article className="card stat-card">
          <p className="stat-value">{stats.totalApplications}</p>
          <p className="stat-label">Total applications</p>
        </article>
        <article className="card stat-card">
          <p className="stat-value">{active}</p>
          <p className="stat-label">In progress</p>
        </article>
        <article className="card stat-card">
          <p className="stat-value">{stats.byStatus.INTERVIEW ?? 0}</p>
          <p className="stat-label">At interview</p>
        </article>
        <article className="card stat-card">
          <p className="stat-value">{stats.followUpsDue}</p>
          <p className="stat-label">
            Follow-ups due · <Link to="/follow-ups">view</Link>
          </p>
        </article>
      </section>

      {reminders && <RemindersWidget reminders={reminders} />}

      <section className="card" aria-labelledby="pipeline-title">
        <h2 id="pipeline-title">Pipeline</h2>
        {stats.totalApplications === 0 ? (
          <EmptyState title="No applications yet">
            <p className="muted">Add your first application to start tracking your pipeline.</p>
          </EmptyState>
        ) : (
          <ul className="pipeline-bars">
            {STATUSES.map((status) => {
              const count = stats.byStatus[status] ?? 0;
              return (
                <li key={status}>
                  <span className="pipeline-label">{STATUS_LABELS[status]}</span>
                  <span className="pipeline-track" aria-hidden="true">
                    <span
                      className={`pipeline-fill fill-${status.toLowerCase()}`}
                      style={{ width: `${(count / maxCount) * 100}%` }}
                    />
                  </span>
                  <span className="pipeline-count">{count}</span>
                </li>
              );
            })}
          </ul>
        )}
      </section>

      <section className="card" aria-labelledby="recent-title">
        <div className="section-head">
          <h2 id="recent-title">Recent applications</h2>
          <Link to="/applications">View all</Link>
        </div>
        {recent.length === 0 ? (
          <p className="muted">Nothing here yet.</p>
        ) : (
          <ul className="app-list">
            {recent.map((app) => (
              <li key={app.id}>
                <ApplicationSummary app={app} />
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
