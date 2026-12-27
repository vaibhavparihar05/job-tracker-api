import { useEffect, useState } from 'react';
import { api } from '../api';
import { formatDateTime } from '../format';
import { STATUS_LABELS, type StatusHistoryEntry } from '../types';
import { StatusBadge } from './ui';

/**
 * Status-transition timeline for one application (GET /{id}/history,
 * oldest first). Loads independently of the edit form: a history failure
 * shows a small note instead of blocking editing. Applications created
 * before status history existed show a single backfilled entry — the note
 * under the list says transitions before that were not recorded.
 */
export function StatusHistoryTimeline({ applicationId }: { applicationId: number }) {
  const [entries, setEntries] = useState<StatusHistoryEntry[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let cancelled = false;
    setEntries(null);
    setFailed(false);
    api
      .applicationHistory(applicationId)
      .then((history) => {
        if (!cancelled) setEntries(history);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
    };
  }, [applicationId]);

  return (
    <section className="card" aria-labelledby="history-heading">
      <h2 id="history-heading">Status history</h2>
      {failed && (
        <p className="muted" role="status">
          Could not load the status history. Editing still works.
        </p>
      )}
      {!failed && entries == null && (
        <p className="muted" role="status">
          Loading history…
        </p>
      )}
      {entries != null && entries.length === 0 && (
        <p className="muted">No status changes recorded yet.</p>
      )}
      {entries != null && entries.length > 0 && (
        <>
          <ol className="history-timeline">
            {entries.map((entry) => (
              <li key={entry.id} className="history-entry">
                <span className="history-change">
                  {entry.fromStatus == null ? (
                    <>
                      Created as <StatusBadge status={entry.toStatus} />
                    </>
                  ) : (
                    <>
                      <StatusBadge status={entry.fromStatus} />
                      <span aria-hidden="true"> → </span>
                      <span className="visually-hidden">
                        {`changed from ${STATUS_LABELS[entry.fromStatus]} to `}
                      </span>
                      <StatusBadge status={entry.toStatus} />
                    </>
                  )}
                </span>
                <time className="history-when muted" dateTime={entry.changedAt}>
                  {formatDateTime(entry.changedAt)}
                </time>
              </li>
            ))}
          </ol>
          <p className="hint">
            Recorded from creation onward. Applications added before status
            history existed show one starting entry; earlier moves were not
            recorded.
          </p>
        </>
      )}
    </section>
  );
}
