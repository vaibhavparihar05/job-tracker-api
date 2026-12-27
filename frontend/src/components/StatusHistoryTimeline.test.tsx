import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { StatusHistoryTimeline } from './StatusHistoryTimeline';
import type { StatusHistoryEntry } from '../types';

const applicationHistory = vi.fn();

vi.mock('../api', () => ({
  api: {
    applicationHistory: (...args: unknown[]) => applicationHistory(...args),
  },
}));

const ENTRIES: StatusHistoryEntry[] = [
  {
    id: 1,
    applicationId: 7,
    fromStatus: null,
    toStatus: 'APPLIED',
    changedAt: '2026-12-20T10:00:00Z',
  },
  {
    id: 2,
    applicationId: 7,
    fromStatus: 'APPLIED',
    toStatus: 'SCREENING',
    changedAt: '2026-12-22T10:00:00Z',
  },
  {
    id: 3,
    applicationId: 7,
    fromStatus: 'SCREENING',
    toStatus: 'REJECTED',
    changedAt: '2026-12-24T10:00:00Z',
  },
];

beforeEach(() => {
  vi.clearAllMocks();
});

describe('StatusHistoryTimeline', () => {
  it('renders creation and transitions oldest first with the honest note', async () => {
    applicationHistory.mockResolvedValue(ENTRIES);
    render(<StatusHistoryTimeline applicationId={7} />);

    expect(await screen.findByText(/Created as/)).toBeTruthy();
    expect(applicationHistory).toHaveBeenCalledWith(7);
    const items = screen.getAllByRole('listitem');
    expect(items).toHaveLength(3);
    expect(items[0].textContent).toContain('Applied');
    expect(items[1].textContent).toContain('Screening');
    expect(items[2].textContent).toContain('Rejected');
    // Screen-reader wording for the arrow transitions.
    expect(screen.getByText(/changed from Screening to/)).toBeTruthy();
    expect(screen.getByText(/earlier moves were not recorded/)).toBeTruthy();
  });

  it('shows an empty state when nothing is recorded', async () => {
    applicationHistory.mockResolvedValue([]);
    render(<StatusHistoryTimeline applicationId={7} />);

    expect(await screen.findByText('No status changes recorded yet.')).toBeTruthy();
  });

  it('shows a non-blocking note when history fails to load', async () => {
    applicationHistory.mockRejectedValue(new Error('boom'));
    render(<StatusHistoryTimeline applicationId={7} />);

    expect(
      await screen.findByText(/Could not load the status history\. Editing still works\./),
    ).toBeTruthy();
  });
});
