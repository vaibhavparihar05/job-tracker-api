import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import type { ImportReport } from '../types';
import { CsvImportDialog } from './CsvImportDialog';

vi.mock('../api', async (importOriginal) => {
  const original = await importOriginal<typeof import('../api')>();
  return { ...original, api: { ...original.api, importCsv: vi.fn() } };
});

const importCsv = vi.mocked(api.importCsv);

const previewReport: ImportReport = {
  dryRun: true,
  totalRows: 3,
  imported: 1,
  skippedDuplicates: 1,
  errors: [{ row: 4, message: 'company is required' }],
};

function chooseFile() {
  const input = screen.getByLabelText('CSV file') as HTMLInputElement;
  const file = new File(['company,role\nAcme,Dev\n'], 'apps.csv', { type: 'text/csv' });
  fireEvent.change(input, { target: { files: [file] } });
  return file;
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe('CsvImportDialog', () => {
  it('previews with dry-run first, then imports on confirm', async () => {
    importCsv
      .mockResolvedValueOnce(previewReport)
      .mockResolvedValueOnce({ ...previewReport, dryRun: false });
    const onImported = vi.fn();
    const onClose = vi.fn();
    render(<CsvImportDialog onClose={onClose} onImported={onImported} />);

    const file = chooseFile();
    fireEvent.click(screen.getByRole('button', { name: 'Preview import' }));

    expect(await screen.findByText(/1 to import/)).toBeTruthy();
    expect(screen.getByText(/Row 4: company is required/)).toBeTruthy();
    expect(importCsv).toHaveBeenCalledWith(file, true);
    expect(onImported).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Import 1 application' }));
    await waitFor(() => expect(onImported).toHaveBeenCalledTimes(1));
    expect(importCsv).toHaveBeenLastCalledWith(file, false);
    expect(onClose).toHaveBeenCalled();
  });

  it('disables preview until a file is chosen and import when nothing would import', async () => {
    importCsv.mockResolvedValue({ ...previewReport, imported: 0 });
    render(<CsvImportDialog onClose={vi.fn()} onImported={vi.fn()} />);

    const previewButton = screen.getByRole('button', { name: 'Preview import' });
    expect((previewButton as HTMLButtonElement).disabled).toBe(true);

    chooseFile();
    fireEvent.click(previewButton);
    const importButton = await screen.findByRole('button', { name: 'Import 0 applications' });
    expect((importButton as HTMLButtonElement).disabled).toBe(true);
  });

  it('shows the backend error message when the preview fails', async () => {
    const { ApiError } = await import('../api');
    importCsv.mockRejectedValue(new ApiError(400, 'CSV header must include at least company and role columns'));
    render(<CsvImportDialog onClose={vi.fn()} onImported={vi.fn()} />);

    chooseFile();
    fireEvent.click(screen.getByRole('button', { name: 'Preview import' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByText(/CSV header must include/)).toBeTruthy();
  });
});
