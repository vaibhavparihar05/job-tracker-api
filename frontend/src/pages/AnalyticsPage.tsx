import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { EmptyState, ErrorState, Loading, StatusBadge } from '../components/ui';
import { formatDate } from '../format';
import type { AnalyticsResponse } from '../types';

function percent(rate: number | null): string {
  return rate === null ? '—' : `${Math.round(rate * 100)}%`;
}

function money(value: number | null): string {
  return value === null ? '—' : value.toLocaleString('en-IN');
}

export function AnalyticsPage() {
  const [data, setData] = useState<AnalyticsResponse | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await api.analytics());
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) return <Loading label="Loading analytics…" />;
  if (error || !data) return <ErrorState error={error} onRetry={() => void load()} />;

  const { funnel } = data;
  const stages = [
    { label: 'Applied', count: funnel.applied, rate: null as number | null, rateLabel: '' },
    {
      label: 'Screening',
      count: funnel.screening,
      rate: funnel.appliedToScreeningRate,
      rateLabel: 'of applied reached screening',
    },
    {
      label: 'Interview',
      count: funnel.interview,
      rate: funnel.screeningToInterviewRate,
      rateLabel: 'of screening reached interview',
    },
    {
      label: 'Offer',
      count: funnel.offer,
      rate: funnel.interviewToOfferRate,
      rateLabel: 'of interviews reached offer',
    },
  ];
  const maxStage = Math.max(1, funnel.applied);
  const maxWeek = Math.max(1, ...data.applicationsPerWeek.map((w) => w.count));
  const maxLocation = Math.max(1, ...data.topLocations.map((l) => l.count));

  return (
    <>
      <div className="page-head">
        <h1>Analytics</h1>
        <span className="muted">{data.totalApplications} applications</span>
      </div>

      {data.totalApplications === 0 ? (
        <section className="card">
          <EmptyState title="No applications yet">
            <p className="muted">
              Add applications and this page fills in with your funnel, weekly volume and
              stale-application warnings.
            </p>
          </EmptyState>
        </section>
      ) : (
        <>
          <section className="card" aria-labelledby="funnel-title">
            <h2 id="funnel-title">Pipeline funnel</h2>
            <ul className="pipeline-bars">
              {stages.map((stage) => (
                <li key={stage.label}>
                  <span className="pipeline-label">{stage.label}</span>
                  <span className="pipeline-track" aria-hidden="true">
                    <span
                      className="pipeline-fill fill-applied"
                      style={{ width: `${(stage.count / maxStage) * 100}%` }}
                    />
                  </span>
                  <span className="pipeline-count">{stage.count}</span>
                </li>
              ))}
            </ul>
            <ul className="analytics-rates">
              {stages.slice(1).map((stage) => (
                <li key={stage.label}>
                  <strong>{percent(stage.rate)}</strong> {stage.rateLabel}
                </li>
              ))}
              <li>
                <strong>{percent(funnel.appliedToOfferRate)}</strong> of applied reached offer
                overall
              </li>
            </ul>
            <p className="muted analytics-note">{data.note}</p>
          </section>

          <section className="card" aria-labelledby="weekly-title">
            <h2 id="weekly-title">Applications per week (last 8 weeks)</h2>
            <div
              className="weekly-chart"
              role="img"
              aria-label={data.applicationsPerWeek
                .map((w) => `Week of ${formatDate(w.weekStart)}: ${w.count}`)
                .join('; ')}
            >
              {data.applicationsPerWeek.map((week) => (
                <div className="weekly-bar-wrap" key={week.weekStart}>
                  <span className="weekly-count">{week.count}</span>
                  <span
                    className="weekly-bar"
                    style={{ height: `${Math.max(4, (week.count / maxWeek) * 100)}%` }}
                    aria-hidden="true"
                  />
                  <span className="weekly-label">{formatDate(week.weekStart)}</span>
                </div>
              ))}
            </div>
          </section>

          <section className="card" aria-labelledby="locations-title">
            <h2 id="locations-title">Top locations</h2>
            {data.topLocations.length === 0 ? (
              <p className="muted">No locations recorded yet.</p>
            ) : (
              <ul className="pipeline-bars">
                {data.topLocations.map((loc) => (
                  <li key={loc.location}>
                    <span className="pipeline-label">{loc.location}</span>
                    <span className="pipeline-track" aria-hidden="true">
                      <span
                        className="pipeline-fill fill-screening"
                        style={{ width: `${(loc.count / maxLocation) * 100}%` }}
                      />
                    </span>
                    <span className="pipeline-count">{loc.count}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="card" aria-labelledby="salary-title">
            <h2 id="salary-title">Salary ranges recorded</h2>
            {data.salary.withSalaryMin === 0 && data.salary.withSalaryMax === 0 ? (
              <p className="muted">No salary figures recorded yet.</p>
            ) : (
              <ul className="analytics-rates">
                <li>
                  Median minimum <strong>{money(data.salary.medianSalaryMin)}</strong> (
                  {data.salary.withSalaryMin} applications)
                </li>
                <li>
                  Median maximum <strong>{money(data.salary.medianSalaryMax)}</strong> (
                  {data.salary.withSalaryMax} applications)
                </li>
                <li>
                  Recorded span <strong>{money(data.salary.lowestSalaryMin)}</strong> –{' '}
                  <strong>{money(data.salary.highestSalaryMax)}</strong>
                </li>
              </ul>
            )}
            <p className="muted analytics-note">
              Plain numbers as recorded on each application; the API stores no currency.
            </p>
          </section>

          <section className="card" aria-labelledby="stale-title">
            <h2 id="stale-title">Stale applications ({data.staleCount})</h2>
            <p className="muted">
              Active applications with no update in 14+ days — worth a follow-up or a decision.
            </p>
            {data.staleApplications.length === 0 ? (
              <p className="muted">Nothing stale. Your pipeline is current.</p>
            ) : (
              <ul className="app-list">
                {data.staleApplications.map((app) => (
                  <li key={app.id} className="stale-row">
                    <span>
                      <Link to={`/applications/${app.id}/edit`}>{app.company}</Link> — {app.role}{' '}
                      <StatusBadge status={app.status} />
                    </span>
                    <span className="due">{app.daysSinceUpdate} days since update</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </>
  );
}
