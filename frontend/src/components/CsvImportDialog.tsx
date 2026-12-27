import { useEffect, useRef, useState } from 'react';
import { ApiError, api } from '../api';
import type { ImportReport } from '../types';

interface Props {
  onClose: () => void;
  /** Called after a real (non-dry-run) import so the list can reload. */
  onImported: (report: ImportReport) => void;
}

/**
 * CSV import with a mandatory dry-run preview: pick a file, see exactly
 * what would happen (imported / duplicates skipped / row errors), then
 * confirm. Nothing is saved during the preview.
 */
export function CsvImportDialog({ onClose, onImported }: Props) {
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<ImportReport | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    fileInputRef.current?.focus();
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') onClose();
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  async function run(dryRun: boolean) {
    if (!file) return;
    setBusy(true);
    setError(null);
    try {
      const report = await api.importCsv(file, dryRun);
      if (dryRun) {
        setPreview(report);
      } else {
        onImported(report);
        onClose();
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Import failed. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="dialog-backdrop" onClick={onClose}>
      <div
        className="card dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="csv-import-title"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id="csv-import-title">Import applications from CSV</h2>
        <p className="muted">
          Use the export format: a header row with at least{' '}
          <code>company,role</code> (plus optional location, jobUrl, status,
          appliedDate, followUpDate, salaryMin, salaryMax, notes). Duplicates
          (same company, role and applied date) are skipped. You will preview
          the result before anything is saved.
        </p>

        <div className="field">
          <label htmlFor="csv-file">CSV file</label>
          <input
            id="csv-file"
            ref={fileInputRef}
            type="file"
            accept=".csv,text/csv"
            onChange={(e) => {
              setFile(e.target.files?.[0] ?? null);
              setPreview(null);
              setError(null);
            }}
          />
        </div>

        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}

        {preview && (
          <div className="import-preview" role="status">
            <p>
              Preview of {preview.totalRows} row{preview.totalRows === 1 ? '' : 's'}:{' '}
              <strong>{preview.imported} to import</strong>,{' '}
              {preview.skippedDuplicates} duplicate
              {preview.skippedDuplicates === 1 ? '' : 's'} skipped,{' '}
              {preview.errors.length} error{preview.errors.length === 1 ? '' : 's'}.
            </p>
            {preview.errors.length > 0 && (
              <ul className="import-errors">
                {preview.errors.slice(0, 10).map((rowError) => (
                  <li key={rowError.row}>
                    Row {rowError.row}: {rowError.message}
                  </li>
                ))}
                {preview.errors.length > 10 && (
                  <li>…and {preview.errors.length - 10} more</li>
                )}
              </ul>
            )}
          </div>
        )}

        <div className="form-actions">
          <button type="button" className="button button-secondary" onClick={onClose}>
            Cancel
          </button>
          {!preview ? (
            <button
              type="button"
              className="button button-primary"
              disabled={!file || busy}
              onClick={() => void run(true)}
            >
              {busy ? 'Checking…' : 'Preview import'}
            </button>
          ) : (
            <button
              type="button"
              className="button button-primary"
              disabled={busy || preview.imported === 0}
              onClick={() => void run(false)}
            >
              {busy
                ? 'Importing…'
                : `Import ${preview.imported} application${preview.imported === 1 ? '' : 's'}`}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
