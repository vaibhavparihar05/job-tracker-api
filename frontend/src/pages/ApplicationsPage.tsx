import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { CsvImportDialog } from '../components/CsvImportDialog';
import { ApplicationSummary, EmptyState, ErrorState, Loading } from '../components/ui';
import {
  STATUSES,
  STATUS_LABELS,
  type ApplicationStatus,
  type JobApplication,
  type PageResponse,
} from '../types';

const SORTS = [
  { value: 'appliedDate,desc', label: 'Applied date · newest' },
  { value: 'appliedDate,asc', label: 'Applied date · oldest' },
  { value: 'followUpDate,asc', label: 'Follow-up date · soonest' },
  { value: 'company,asc', label: 'Company · A–Z' },
] as const;

export function ApplicationsPage() {
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState<ApplicationStatus | ''>('');
  const [sort, setSort] = useState<string>(SORTS[0].value);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [result, setResult] = useState<PageResponse<JobApplication> | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState<string | null>(null);
  const [showImport, setShowImport] = useState(false);
  const [exporting, setExporting] = useState(false);

  // Debounce typing so we don't hit the API on every keystroke.
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setSearch(searchInput);
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResult(await api.listApplications({ status, search, page, size, sort }));
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [status, search, page, size, sort]);

  useEffect(() => {
    void load();
  }, [load]);

  async function onDelete(app: JobApplication) {
    if (!window.confirm(`Delete the ${app.company} application? This cannot be undone.`)) return;
    try {
      await api.deleteApplication(app.id);
      setNotice(`Deleted ${app.company}.`);
      // Step back a page if we just emptied the last one.
      if (result && result.content.length === 1 && page > 0) setPage(page - 1);
      else await load();
    } catch (err) {
      setError(err);
    }
  }

  async function onExport() {
    setExporting(true);
    try {
      await api.exportCsv();
      setNotice('Exported your applications to job-applications.csv.');
    } catch (err) {
      setError(err);
    } finally {
      setExporting(false);
    }
  }

  return (
    <>
      <div className="page-head">
        <h1>Applications</h1>
        <div className="app-actions">
          <button
            type="button"
            className="button button-secondary"
            disabled={exporting}
            onClick={() => void onExport()}
          >
            {exporting ? 'Exporting…' : 'Export CSV'}
          </button>
          <button
            type="button"
            className="button button-secondary"
            onClick={() => setShowImport(true)}
          >
            Import CSV
          </button>
          <Link to="/applications/new" className="button button-primary">
            Add application
          </Link>
        </div>
      </div>

      {showImport && (
        <CsvImportDialog
          onClose={() => setShowImport(false)}
          onImported={(report) => {
            setNotice(
              `Imported ${report.imported} application${report.imported === 1 ? '' : 's'}` +
                (report.skippedDuplicates > 0
                  ? `, skipped ${report.skippedDuplicates} duplicate${report.skippedDuplicates === 1 ? '' : 's'}`
                  : '') +
                (report.errors.length > 0
                  ? `, ${report.errors.length} row${report.errors.length === 1 ? '' : 's'} had errors`
                  : '') +
                '.',
            );
            setPage(0);
            void load();
          }}
        />
      )}

      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}

      <form className="card filters" role="search" onSubmit={(e) => e.preventDefault()}>
        <div className="field">
          <label htmlFor="search">Search company or role</label>
          <input
            id="search"
            type="search"
            placeholder="e.g. Spring Boot"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
        </div>
        <div className="field">
          <label htmlFor="status-filter">Status</label>
          <select
            id="status-filter"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value as ApplicationStatus | '');
              setPage(0);
            }}
          >
            <option value="">All statuses</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {STATUS_LABELS[s]}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="sort">Sort by</label>
          <select
            id="sort"
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(0);
            }}
          >
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="page-size">Per page</label>
          <select
            id="page-size"
            value={size}
            onChange={(e) => {
              setSize(Number(e.target.value));
              setPage(0);
            }}
          >
            {[10, 20, 50].map((n) => (
              <option key={n} value={n}>
                {n}
              </option>
            ))}
          </select>
        </div>
      </form>

      {loading ? (
        <Loading label="Loading applications…" />
      ) : error ? (
        <ErrorState error={error} onRetry={() => void load()} />
      ) : !result || result.totalElements === 0 ? (
        <EmptyState
          title={search || status ? 'No applications match' : 'No applications yet'}
        >
          <p className="muted">
            {search || status
              ? 'Try a different search or clear the status filter.'
              : 'Add your first application to start tracking.'}
          </p>
          {!search && !status && (
            <Link to="/applications/new" className="button button-primary">
              Add application
            </Link>
          )}
        </EmptyState>
      ) : (
        <section className="card" aria-label="Application list">
          <p className="muted" role="status">
            {result.totalElements} application{result.totalElements === 1 ? '' : 's'} · page{' '}
            {result.page + 1} of {result.totalPages}
          </p>
          <ul className="app-list">
            {result.content.map((app) => (
              <li key={app.id} className="app-row">
                <ApplicationSummary app={app} />
                <div className="app-actions">
                  <Link
                    to={`/applications/${app.id}/edit`}
                    className="button button-secondary button-small"
                  >
                    Edit
                  </Link>
                  <button
                    type="button"
                    className="button button-danger button-small"
                    onClick={() => void onDelete(app)}
                  >
                    Delete
                  </button>
                </div>
              </li>
            ))}
          </ul>
          <nav className="pagination" aria-label="Pagination">
            <button
              type="button"
              className="button button-secondary"
              disabled={result.page === 0}
              onClick={() => setPage(page - 1)}
            >
              Previous
            </button>
            <span aria-current="page">
              Page {result.page + 1} of {result.totalPages}
            </span>
            <button
              type="button"
              className="button button-secondary"
              disabled={result.last}
              onClick={() => setPage(page + 1)}
            >
              Next
            </button>
          </nav>
        </section>
      )}
    </>
  );
}
