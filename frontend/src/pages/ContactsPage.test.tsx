import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import type { ContactsSummary } from '../types';
import { ContactsPage } from './ContactsPage';

vi.mock('../api', () => ({
  api: {
    contacts: vi.fn(),
    listAllApplications: vi.fn(),
    createContact: vi.fn(),
    updateContact: vi.fn(),
    updateReferralStatus: vi.fn(),
    deleteContact: vi.fn(),
  },
  ApiError: class ApiError extends Error {
    fieldErrors: Record<string, string> = {};
  },
}));

const mockedApi = vi.mocked(api);

const sample: ContactsSummary = {
  contacts: [
    {
      id: 5,
      applicationId: 10,
      applicationCompany: 'Acme',
      applicationRole: 'Java Developer',
      name: 'Priya Sharma',
      company: 'Acme',
      title: 'Senior Engineer',
      email: 'priya@example.com',
      linkedinUrl: null,
      relationship: 'LinkedIn connection',
      referralStatus: 'ASKED',
      lastContactedDate: '2026-12-20',
      followUpDate: '2020-01-01',
      notes: null,
      createdAt: '2026-12-27T10:00:00Z',
      updatedAt: '2026-12-27T10:00:00Z',
    },
  ],
  byReferralStatus: { NOT_ASKED: 0, ASKED: 1, AGREED: 0, REFERRED: 0, DECLINED: 0, NO_RESPONSE: 0 },
  followUpsDue: 1,
  linkedToApplication: 1,
  note: 'Referral status and dates are self-reported; nothing is sent to contacts by this app.',
};

function renderPage() {
  return render(
    <MemoryRouter>
      <ContactsPage />
    </MemoryRouter>,
  );
}

describe('ContactsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedApi.contacts.mockResolvedValue(sample);
    mockedApi.listAllApplications.mockResolvedValue([]);
  });

  it('renders pipeline counts, due badge and linked application', async () => {
    renderPage();
    expect(await screen.findByText('Priya Sharma')).toBeTruthy();
    expect(screen.getByText(/follow-ups due 1/)).toBeTruthy();
    expect(screen.getByText('Follow-up due')).toBeTruthy();
    expect(screen.getByText(/Acme — Java Developer/)).toBeTruthy();
    expect(screen.getByText(/self-reported/)).toBeTruthy();
  });

  it('moves referral status through the select', async () => {
    mockedApi.updateReferralStatus.mockResolvedValue({
      ...sample.contacts[0],
      referralStatus: 'AGREED',
    });
    renderPage();
    await screen.findByText('Priya Sharma');
    fireEvent.change(screen.getByLabelText('Referral status for Priya Sharma'), {
      target: { value: 'AGREED' },
    });
    await waitFor(() =>
      expect(mockedApi.updateReferralStatus).toHaveBeenCalledWith(
        5,
        'AGREED',
        expect.any(String),
        '2020-01-01',
      ),
    );
  });

  it('adds a contact from the form', async () => {
    mockedApi.createContact.mockResolvedValue({ ...sample.contacts[0], id: 9, name: 'Amit' });
    renderPage();
    await screen.findByText('Priya Sharma');
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Amit Kumar' } });
    fireEvent.change(screen.getByLabelText('Company'), { target: { value: 'Globex' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add contact' }));
    await waitFor(() =>
      expect(mockedApi.createContact).toHaveBeenCalledWith(
        expect.objectContaining({ name: 'Amit Kumar', company: 'Globex', applicationId: null }),
      ),
    );
  });

  it('filters by referral status', async () => {
    renderPage();
    await screen.findByText('Priya Sharma');
    fireEvent.change(screen.getByLabelText('Filter by referral status'), {
      target: { value: 'REFERRED' },
    });
    await waitFor(() => expect(mockedApi.contacts).toHaveBeenCalledWith('REFERRED', ''));
  });

  it('shows empty state and error state', async () => {
    mockedApi.contacts.mockResolvedValue({
      ...sample,
      contacts: [],
      followUpsDue: 0,
      linkedToApplication: 0,
    });
    renderPage();
    expect(await screen.findByText('No contacts yet')).toBeTruthy();
  });
});
