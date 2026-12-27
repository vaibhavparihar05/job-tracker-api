import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api';
import type { PrepSummary } from '../types';
import { InterviewPrepPage } from './InterviewPrepPage';

vi.mock('../api', () => ({
  api: {
    prepSummary: vi.fn(),
    createPrepQuestion: vi.fn(),
    updatePrepQuestion: vi.fn(),
    deletePrepQuestion: vi.fn(),
    createChecklistItem: vi.fn(),
    toggleChecklistItem: vi.fn(),
    deleteChecklistItem: vi.fn(),
    seedDefaultChecklist: vi.fn(),
  },
  ApiError: class ApiError extends Error {},
}));

const mockedApi = vi.mocked(api);

const sample: PrepSummary = {
  applicationId: 10,
  company: 'Acme',
  role: 'Java Developer',
  questions: [
    {
      id: 1,
      applicationId: 10,
      category: 'TECHNICAL',
      question: 'Explain JPA',
      answerNotes: 'Entities, repositories, transactions.',
      confidence: 4,
      practiced: true,
      createdAt: '2026-12-27T10:00:00Z',
      updatedAt: '2026-12-27T10:00:00Z',
    },
    {
      id: 2,
      applicationId: 10,
      category: 'BEHAVIORAL',
      question: 'Tell me about a conflict',
      answerNotes: null,
      confidence: null,
      practiced: false,
      createdAt: '2026-12-27T10:00:00Z',
      updatedAt: '2026-12-27T10:00:00Z',
    },
  ],
  questionsByCategory: { TECHNICAL: 1, BEHAVIORAL: 1, COMPANY: 0 },
  practicedCount: 1,
  averageConfidence: 4,
  checklist: [
    {
      id: 3,
      applicationId: 10,
      label: 'Research the company and role',
      done: true,
      sortOrder: 0,
      createdAt: '2026-12-27T10:00:00Z',
      updatedAt: '2026-12-27T10:00:00Z',
    },
    {
      id: 4,
      applicationId: 10,
      label: 'Mock interview',
      done: false,
      sortOrder: 1,
      createdAt: '2026-12-27T10:00:00Z',
      updatedAt: '2026-12-27T10:00:00Z',
    },
  ],
  checklistDone: 1,
  checklistTotal: 2,
  note: 'Confidence and practiced flags are self-reported.',
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/applications/10/prep']}>
      <Routes>
        <Route path="/applications/:id/prep" element={<InterviewPrepPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('InterviewPrepPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedApi.prepSummary.mockResolvedValue(sample);
  });

  it('renders progress, checklist and question bank', async () => {
    renderPage();
    expect(await screen.findByText(/Interview prep — Acme/)).toBeTruthy();
    expect(screen.getByText(/average confidence 4\.0\/5/)).toBeTruthy();
    expect(screen.getByText(/checklist 1\/2 \(50%\)/)).toBeTruthy();
    expect(screen.getByText('Explain JPA')).toBeTruthy();
    expect(screen.getByText('Tell me about a conflict')).toBeTruthy();
    expect(screen.getByRole('checkbox', { name: /Research the company and role/ })).toBeTruthy();
  });

  it('filters questions by category', async () => {
    renderPage();
    await screen.findByText('Explain JPA');
    fireEvent.change(screen.getByLabelText('Filter by category'), { target: { value: 'BEHAVIORAL' } });
    expect(screen.queryByText('Explain JPA')).toBeNull();
    expect(screen.getByText('Tell me about a conflict')).toBeTruthy();
  });

  it('adds a question and reloads', async () => {
    mockedApi.createPrepQuestion.mockResolvedValue({ ...sample.questions[0], id: 9 });
    renderPage();
    await screen.findByText('Explain JPA');
    fireEvent.change(screen.getByLabelText('Question'), {
      target: { value: 'Why do you want this role?' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Add question' }));
    await waitFor(() =>
      expect(mockedApi.createPrepQuestion).toHaveBeenCalledWith(10, {
        category: 'TECHNICAL',
        question: 'Why do you want this role?',
        answerNotes: null,
        confidence: null,
        practiced: false,
      }),
    );
    expect(await screen.findByText('Question added to the bank.')).toBeTruthy();
  });

  it('rejects a blank question without calling the API', async () => {
    renderPage();
    await screen.findByText('Explain JPA');
    fireEvent.click(screen.getByRole('button', { name: 'Add question' }));
    expect(await screen.findByText('Question is required.')).toBeTruthy();
    expect(mockedApi.createPrepQuestion).not.toHaveBeenCalled();
  });

  it('toggles checklist items and seeds defaults', async () => {
    mockedApi.toggleChecklistItem.mockResolvedValue({ ...sample.checklist[1], done: true });
    mockedApi.seedDefaultChecklist.mockResolvedValue(sample.checklist);
    renderPage();
    await screen.findByText('Mock interview');
    fireEvent.click(screen.getByRole('checkbox', { name: /Mock interview/ }));
    await waitFor(() => expect(mockedApi.toggleChecklistItem).toHaveBeenCalledWith(10, 4));
    fireEvent.click(screen.getByRole('button', { name: 'Add standard checklist' }));
    await waitFor(() => expect(mockedApi.seedDefaultChecklist).toHaveBeenCalledWith(10));
  });

  it('shows an error state when prep cannot load', async () => {
    mockedApi.prepSummary.mockRejectedValue(new Error('Job application 10 not found'));
    renderPage();
    expect(await screen.findByText('Job application 10 not found')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});
