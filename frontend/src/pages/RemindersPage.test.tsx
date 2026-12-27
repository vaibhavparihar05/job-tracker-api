import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import { RemindersWidget } from '../components/RemindersWidget';
import type { RemindersResponse } from '../types';
import { RemindersPage } from './RemindersPage';

vi.mock('../api', () => ({
  api: { reminders: vi.fn() },
  ApiError: class ApiError extends Error {},
}));

const mockedApi = vi.mocked(api);

const sample: RemindersResponse = {
  generatedAt: '2026-12-27T10:00:00Z',
  today: '2026-12-27',
  overdueCount: 1,
  overdue: [
    {
      id: 1,
      company: 'Acme',
      role: 'Java Developer',
      status: 'APPLIED',
      followUpDate: '2026-12-24',
      daysUntilFollowUp: -3,
      suggestedAction: 'Follow up today — 3 days overdue.',
    },
  ],
  dueTodayCount: 0,
  dueToday: [],
  dueNext7DaysCount: 1,
  dueNext7Days: [
    {
      id: 2,
      company: 'Globex',
      role: 'Backend Developer',
      status: 'SCREENING',
      followUpDate: '2027-01-02',
      daysUntilFollowUp: 6,
      suggestedAction: 'Follow-up due in 6 days — prepare a short nudge.',
    },
  ],
  staleCount: 1,
  stale: [
    {
      id: 3,
      company: 'Initech',
      role: 'Java Developer',
      status: 'APPLIED',
      updatedAt: '2026-12-01T10:00:00Z',
      daysSinceUpdate: 26,
      suggestedAction: 'No update in 26 days — send a nudge, or close it out.',
    },
  ],
  interviewStageCount: 1,
  interviewStage: [
    {
      id: 4,
      company: 'Umbrella',
      role: 'Java Developer',
      status: 'INTERVIEW',
      followUpDate: null,
      daysUntilFollowUp: null,
      suggestedAction: 'Interview stage — confirm the schedule and prepare.',
    },
  ],
  suggestedActions: [
    'Send 1 overdue follow-up today, oldest first.',
    'Prepare for 1 interview-stage application.',
  ],
  note: 'Rule-based digest; nothing is emailed or sent. There is no interview-date field.',
};

const allClear: RemindersResponse = {
  ...sample,
  overdueCount: 0,
  overdue: [],
  dueNext7DaysCount: 0,
  dueNext7Days: [],
  staleCount: 0,
  stale: [],
  interviewStageCount: 0,
  interviewStage: [],
  suggestedActions: ['Nothing needs attention right now.'],
};

beforeEach(() => {
  vi.clearAllMocks();
  mockedApi.reminders.mockResolvedValue(sample);
});

function renderPage() {
  return render(
    <MemoryRouter>
      <RemindersPage />
    </MemoryRouter>,
  );
}

describe('RemindersPage', () => {
  it('renders groups, suggested actions and the honest note', async () => {
    renderPage();
    expect(await screen.findByText('Overdue follow-ups (1)')).toBeTruthy();
    expect(screen.getByText('Due today (0)')).toBeTruthy();
    expect(screen.getByText('Due in the next 7 days (1)')).toBeTruthy();
    expect(screen.getByText('At interview stage (1)')).toBeTruthy();
    expect(screen.getByText('Stale applications (1)')).toBeTruthy();
    expect(screen.getByText(/Send 1 overdue follow-up today/)).toBeTruthy();
    expect(screen.getAllByText(/3 days overdue/).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/No update in 26 days/).length).toBeGreaterThan(0);
    expect(screen.getByText(/nothing is emailed/)).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Acme' }).getAttribute('href')).toBe(
      '/applications/1/edit',
    );
  });

  it('shows the all-clear state when nothing needs attention', async () => {
    mockedApi.reminders.mockResolvedValue(allClear);
    renderPage();
    expect(await screen.findByText('All clear')).toBeTruthy();
    expect(screen.getByText(/Nothing needs attention/)).toBeTruthy();
  });

  it('shows an error state when the digest call fails', async () => {
    mockedApi.reminders.mockRejectedValue(new Error('API down'));
    renderPage();
    expect(await screen.findByText('API down')).toBeTruthy();
  });
});

describe('RemindersWidget', () => {
  it('shows counts, top action and urgent items with a digest link', () => {
    render(
      <MemoryRouter>
        <RemindersWidget reminders={sample} />
      </MemoryRouter>,
    );
    expect(screen.getAllByText(/overdue/).length).toBeGreaterThan(0);
    expect(screen.getByText(/Send 1 overdue follow-up today/)).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Acme' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'View digest' }).getAttribute('href')).toBe(
      '/reminders',
    );
  });

  it('shows the quiet state when nothing is due', () => {
    render(
      <MemoryRouter>
        <RemindersWidget reminders={allClear} />
      </MemoryRouter>,
    );
    expect(screen.getByText('Nothing needs attention right now.')).toBeTruthy();
  });
});
