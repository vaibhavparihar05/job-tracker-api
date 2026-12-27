import { useCallback, useEffect, useState } from 'react';
import type { DragEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { ApplicationSummary, EmptyState, ErrorState, Loading } from '../components/ui';
import { STATUSES, STATUS_LABELS, type ApplicationStatus, type JobApplication } from '../types';

export function BoardPage() {
  const [apps, setApps] = useState<JobApplication[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [dragOver, setDragOver] = useState<ApplicationStatus | null>(null);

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

  async function move(app: JobApplication, status: ApplicationStatus) {
    if (app.status === status) return;
    const previous = apps;
    // Optimistic update; roll back if the PATCH fails.
    setApps((prev) => prev.map((a) => (a.id === app.id ? { ...a, status } : a)));
    try {
      const updated = await api.updateStatus(app.id, status);
      setApps((prev) => prev.map((a) => (a.id === app.id ? updated : a)));
      setNotice(`${app.company} moved to ${STATUS_LABELS[status]}.`);
    } catch (err) {
      setApps(previous);
      setError(err);
    }
  }

  function onDrop(event: DragEvent, status: ApplicationStatus) {
    event.preventDefault();
    setDragOver(null);
    const id = Number(event.dataTransfer.getData('text/plain'));
    const app = apps.find((a) => a.id === id);
    if (app) void move(app, status);
  }

  if (loading) return <Loading label="Loading pipeline board…" />;
  if (error && apps.length === 0) return <ErrorState error={error} onRetry={() => void load()} />;

  return (
    <>
      <div className="page-head">
        <h1>Pipeline board</h1>
        <Link to="/applications/new" className="button button-primary">
          Add application
        </Link>
      </div>
      <p className="muted">
        Drag a card to another column, or use its status menu — both call the same
        status endpoint.
      </p>
      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}
      {error != null && <ErrorState error={error} />}

      {apps.length === 0 ? (
        <EmptyState title="No applications yet">
          <p className="muted">Add an application and it will appear in the Applied column.</p>
        </EmptyState>
      ) : (
        <div className="board">
          {STATUSES.map((status) => {
            const column = apps.filter((a) => a.status === status);
            return (
              <section
                key={status}
                className={`board-column${dragOver === status ? ' board-column-over' : ''}`}
                aria-label={`${STATUS_LABELS[status]} (${column.length})`}
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragOver(status);
                }}
                onDragLeave={() => setDragOver(null)}
                onDrop={(e) => onDrop(e, status)}
              >
                <h2 className="board-title">
                  {STATUS_LABELS[status]} <span className="board-count">{column.length}</span>
                </h2>
                {column.length === 0 ? (
                  <p className="muted board-empty">No applications</p>
                ) : (
                  <ul className="board-cards">
                    {column.map((app) => (
                      <li
                        key={app.id}
                        className="card board-card"
                        draggable
                        onDragStart={(e) => e.dataTransfer.setData('text/plain', String(app.id))}
                      >
                        <ApplicationSummary app={app} />
                        <label className="board-move">
                          <span className="visually-hidden">
                            Move {app.company} to status
                          </span>
                          <select
                            value={app.status}
                            onChange={(e) =>
                              void move(app, e.target.value as ApplicationStatus)
                            }
                          >
                            {STATUSES.map((s) => (
                              <option key={s} value={s}>
                                {STATUS_LABELS[s]}
                              </option>
                            ))}
                          </select>
                        </label>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            );
          })}
        </div>
      )}
    </>
  );
}
