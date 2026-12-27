import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import type { JobApplication } from '../types';
import { BoardPage } from './BoardPage';

vi.mock('../api', () => ({
  api: {
    listAllApplications: vi.fn(),
    updateStatus: vi.fn(),
  },
  ApiError: class ApiError extends Error {},
}));

const app: JobApplication = {
  id: 7,
  company: 'Acme',
  role: 'Developer',
  location: 'Pune',
  jobUrl: null,
  status: 'APPLIED',
  appliedDate: '2026-12-01',
  followUpDate: null,
  salaryMin: null,
  salaryMax: null,
  notes: null,
  createdAt: '2026-12-01T00:00:00Z',
  updatedAt: '2026-12-01T00:00:00Z',
};

const mockedApi = vi.mocked(api);

beforeEach(() => {
  vi.clearAllMocks();
  mockedApi.listAllApplications.mockResolvedValue([app]);
});

function renderBoard() {
  return render(
    <MemoryRouter>
      <BoardPage />
    </MemoryRouter>,
  );
}

describe('BoardPage status menu', () => {
  it('renders the card in its column with a labelled status menu', async () => {
    renderBoard();
    expect(await screen.findByText('Acme')).toBeTruthy();
    const menu = screen.getByLabelText(/Move Acme to status/) as HTMLSelectElement;
    expect(menu.value).toBe('APPLIED');
    expect(screen.getByLabelText('Applied (1)')).toBeTruthy();
    expect(screen.getByLabelText('Interview (0)')).toBeTruthy();
  });

  it('moving via the menu calls PATCH and shows a confirmation notice', async () => {
    mockedApi.updateStatus.mockResolvedValue({ ...app, status: 'INTERVIEW' });
    renderBoard();
    const menu = await screen.findByLabelText(/Move Acme to status/);

    fireEvent.change(menu, { target: { value: 'INTERVIEW' } });

    await waitFor(() => expect(mockedApi.updateStatus).toHaveBeenCalledWith(7, 'INTERVIEW'));
    expect(await screen.findByText('Acme moved to Interview.')).toBeTruthy();
    expect(screen.getByLabelText('Interview (1)')).toBeTruthy();
  });

  it('rolls the card back and shows the error when the PATCH fails', async () => {
    mockedApi.updateStatus.mockRejectedValue(new Error('Server unavailable'));
    renderBoard();
    const menu = (await screen.findByLabelText(/Move Acme to status/)) as HTMLSelectElement;

    fireEvent.change(menu, { target: { value: 'OFFER' } });

    expect(await screen.findByText('Server unavailable')).toBeTruthy();
    await waitFor(() =>
      expect(
        (screen.getByLabelText(/Move Acme to status/) as HTMLSelectElement).value,
      ).toBe('APPLIED'),
    );
    expect(screen.getByLabelText('Applied (1)')).toBeTruthy();
  });

  it('shows the empty state when there are no applications', async () => {
    mockedApi.listAllApplications.mockResolvedValue([]);
    renderBoard();
    expect(await screen.findByText('No applications yet')).toBeTruthy();
  });
});
