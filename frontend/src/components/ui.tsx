import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api';
import { formatDate, formatSalary, isFollowUpDue } from '../format';
import { STATUS_LABELS, type ApplicationStatus, type JobApplication } from '../types';

export function StatusBadge({ status }: { status: ApplicationStatus }) {
  return <span className={`badge badge-${status.toLowerCase()}`}>{STATUS_LABELS[status]}</span>;
}

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return (
    <p className="state" role="status">
      <span className="spinner" aria-hidden="true" /> {label}
    </p>
  );
}

export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const message =
    error instanceof ApiError || error instanceof Error
      ? error.message
      : 'Something went wrong. Please try again.';
  return (
    <div className="state state-error" role="alert">
      <p>{message}</p>
      {onRetry && (
        <button type="button" className="button button-secondary" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="state">
      <p className="state-title">{title}</p>
      {children}
    </div>
  );
}

export function ApplicationSummary({ app }: { app: JobApplication }) {
  const salary = formatSalary(app.salaryMin, app.salaryMax);
  const due = isFollowUpDue(app);
  return (
    <div className="app-summary">
      <div className="app-summary-head">
        <Link to={`/applications/${app.id}/edit`} className="app-company">
          {app.company}
        </Link>
        <StatusBadge status={app.status} />
      </div>
      <p className="app-role">{app.role}</p>
      <p className="app-meta">
        {app.location && <span>{app.location}</span>}
        <span>Applied {formatDate(app.appliedDate)}</span>
        {app.followUpDate && (
          <span className={due ? 'due' : undefined}>
            Follow up {formatDate(app.followUpDate)}
            {due ? ' (due)' : ''}
          </span>
        )}
        {salary && <span>Salary {salary}</span>}
      </p>
      {app.jobUrl && (
        <p className="app-meta">
          <a href={app.jobUrl} target="_blank" rel="noreferrer">
            Job posting
          </a>
        </p>
      )}
    </div>
  );
}
