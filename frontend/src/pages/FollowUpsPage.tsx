import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { ApplicationSummary, EmptyState, ErrorState, Loading } from '../components/ui';
import { isFollowUpDue, isFollowUpUpcoming, todayIso } from '../format';
import type { JobApplication } from '../types';

const byFollowUpDate = (a: JobApplication, b: JobApplication) =>
  (a.followUpDate ?? '').localeCompare(b.followUpDate ?? '');

/**
 * There is no dedicated follow-ups endpoint, so this page derives the list
 * from the paginated applications API using the same rule as the backend
 * stats query (follow-up date reached, application not closed).
 */
export function FollowUpsPage() {
  const [apps, setApps] = useState<JobApplication[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setApps(await api.listAllApplications());
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) return <Loading label="Loading follow-ups…" />;
  if (error) return <ErrorState error={error} onRetry={() => void load()} />;

  const today = todayIso();
  const due = apps.filter((a) => isFollowUpDue(a, today)).sort(byFollowUpDate);
  const upcoming = apps.filter((a) => isFollowUpUpcoming(a, today)).sort(byFollowUpDate);
  const noDate = apps.filter((a) => !a.followUpDate && a.status !== 'REJECTED' && a.status !== 'WITHDRAWN' && a.status !== 'OFFER');

  return (
    <>
      <div className="page-head">
        <h1>Follow-ups</h1>
        <Link to="/applications" className="button button-secondary">
          All applications
        </Link>
      </div>

      <section className="card" aria-labelledby="due-title">
        <h2 id="due-title">Due now ({due.length})</h2>
        {due.length === 0 ? (
          <EmptyState title="Nothing due">
            <p className="muted">No open application has a follow-up date of today or earlier.</p>
          </EmptyState>
        ) : (
          <ul className="app-list">
            {due.map((app) => (
              <li key={app.id}>
                <ApplicationSummary app={app} />
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card" aria-labelledby="upcoming-title">
        <h2 id="upcoming-title">Coming up in the next 14 days ({upcoming.length})</h2>
        {upcoming.length === 0 ? (
          <p className="muted">No follow-ups scheduled in the next two weeks.</p>
        ) : (
          <ul className="app-list">
            {upcoming.map((app) => (
              <li key={app.id}>
                <ApplicationSummary app={app} />
              </li>
            ))}
          </ul>
        )}
      </section>

      {noDate.length > 0 && (
        <section className="card" aria-labelledby="nodate-title">
          <h2 id="nodate-title">Open, but no follow-up date ({noDate.length})</h2>
          <p className="muted">
            These will never show as due until you set a follow-up date — open one to edit it.
          </p>
          <ul className="app-list">
            {noDate.map((app) => (
              <li key={app.id}>
                <ApplicationSummary app={app} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
