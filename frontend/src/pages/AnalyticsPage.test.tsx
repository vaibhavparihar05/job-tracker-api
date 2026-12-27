import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import type { AnalyticsResponse } from '../types';
import { AnalyticsPage } from './AnalyticsPage';

vi.mock('../api', () => ({
  api: { analytics: vi.fn() },
  ApiError: class ApiError extends Error {},
}));

const mockedApi = vi.mocked(api);

const sample: AnalyticsResponse = {
  generatedAt: '2026-12-27T10:00:00Z',
  totalApplications: 5,
  funnel: {
    applied: 5,
    screening: 3,
    interview: 2,
    offer: 1,
    appliedToScreeningRate: 0.6,
    screeningToInterviewRate: 2 / 3,
    interviewToOfferRate: 0.5,
    appliedToOfferRate: 0.2,
  },
  applicationsPerWeek: [
    { weekStart: '2026-12-14', count: 1 },
    { weekStart: '2026-12-21', count: 4 },
  ],
  topLocations: [{ location: 'Pune', count: 3 }],
  salary: {
    withSalaryMin: 3,
    medianSalaryMin: 400000,
    withSalaryMax: 3,
    medianSalaryMax: 700000,
    lowestSalaryMin: 300000,
    highestSalaryMax: 900000,
  },
  staleCount: 1,
  staleApplications: [
    {
      id: 1,
      company: 'Acme',
      role: 'Java Developer',
      status: 'APPLIED',
      updatedAt: '2026-12-01T10:00:00Z',
      daysSinceUpdate: 26,
    },
  ],
  note: 'Funnel uses recorded status history; pre-history rows remain a floor.',
};

beforeEach(() => {
  vi.clearAllMocks();
  mockedApi.analytics.mockResolvedValue(sample);
});

function renderPage() {
  return render(
    <MemoryRouter>
      <AnalyticsPage />
    </MemoryRouter>,
  );
}

describe('AnalyticsPage', () => {
  it('renders funnel counts, conversion rates and the honest history note', async () => {
    renderPage();
    expect(await screen.findByText('Pipeline funnel')).toBeTruthy();
    expect(screen.getByText('60%')).toBeTruthy();
    expect(screen.getByText('67%')).toBeTruthy();
    expect(screen.getByText(/recorded status history/)).toBeTruthy();
    expect(screen.getByText('Pune')).toBeTruthy();
    expect(screen.getByText(/4,00,000/)).toBeTruthy();
  });

  it('lists stale applications with days since update and an edit link', async () => {
    renderPage();
    const link = await screen.findByRole('link', { name: 'Acme' });
    expect(link.getAttribute('href')).toBe('/applications/1/edit');
    expect(screen.getByText('26 days since update')).toBeTruthy();
    expect(screen.getByText('Stale applications (1)')).toBeTruthy();
  });

  it('shows the empty state with zero applications', async () => {
    mockedApi.analytics.mockResolvedValue({
      ...sample,
      totalApplications: 0,
      funnel: {
        applied: 0,
        screening: 0,
        interview: 0,
        offer: 0,
        appliedToScreeningRate: null,
        screeningToInterviewRate: null,
        interviewToOfferRate: null,
        appliedToOfferRate: null,
      },
      topLocations: [],
      staleCount: 0,
      staleApplications: [],
    });
    renderPage();
    expect(await screen.findByText('No applications yet')).toBeTruthy();
    expect(screen.queryByText('Pipeline funnel')).toBeNull();
  });

  it('shows an error state when the API fails', async () => {
    mockedApi.analytics.mockRejectedValue(new Error('backend down'));
    renderPage();
    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByText('backend down')).toBeTruthy();
  });
});
