import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApplicationFormPage } from './ApplicationFormPage';

const createApplication = vi.fn();
const updateApplication = vi.fn();
const getApplication = vi.fn();

vi.mock('../api', () => {
  class ApiError extends Error {
    status: number;
    fieldErrors: Record<string, string>;
    constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
      super(message);
      this.status = status;
      this.fieldErrors = fieldErrors;
    }
  }
  return {
    ApiError,
    api: {
      createApplication: (...args: unknown[]) => createApplication(...args),
      updateApplication: (...args: unknown[]) => updateApplication(...args),
      getApplication: (...args: unknown[]) => getApplication(...args),
    },
  };
});

import { ApiError } from '../api';

beforeEach(() => {
  vi.clearAllMocks();
});

function renderForm() {
  return render(
    <MemoryRouter initialEntries={['/applications/new']}>
      <Routes>
        <Route path="/applications/new" element={<ApplicationFormPage />} />
        <Route path="/applications" element={<p>Applications list</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: 'Add application' }));
}

describe('ApplicationFormPage validation', () => {
  it('shows required-field messages and does not call the API when empty', () => {
    renderForm();
    submit();
    expect(screen.getByText('Company is required')).toBeTruthy();
    expect(screen.getByText('Role is required')).toBeTruthy();
    expect(createApplication).not.toHaveBeenCalled();
    // Errors are wired for assistive tech.
    const company = screen.getByLabelText(/Company/);
    expect(company.getAttribute('aria-invalid')).toBe('true');
    expect(company.getAttribute('aria-describedby')).toBe('company-error');
  });

  it('rejects a job URL without http(s) and a salary max below the min', () => {
    renderForm();
    fireEvent.change(screen.getByLabelText(/Company/), { target: { value: 'Acme' } });
    fireEvent.change(screen.getByLabelText(/Role/), { target: { value: 'Developer' } });
    fireEvent.change(screen.getByLabelText(/Job URL/), { target: { value: 'acme.example/jobs' } });
    fireEvent.change(screen.getByLabelText(/Salary minimum/), { target: { value: '600000' } });
    fireEvent.change(screen.getByLabelText(/Salary maximum/), { target: { value: '400000' } });
    submit();

    expect(screen.getByText('Job URL must start with http:// or https://')).toBeTruthy();
    expect(screen.getByText('Salary maximum must be at least the minimum')).toBeTruthy();
    expect(createApplication).not.toHaveBeenCalled();
  });

  it('rejects negative salaries', () => {
    renderForm();
    fireEvent.change(screen.getByLabelText(/Company/), { target: { value: 'Acme' } });
    fireEvent.change(screen.getByLabelText(/Role/), { target: { value: 'Developer' } });
    fireEvent.change(screen.getByLabelText(/Salary minimum/), { target: { value: '-5' } });
    submit();
    expect(screen.getByText('Salary minimum cannot be negative')).toBeTruthy();
    expect(createApplication).not.toHaveBeenCalled();
  });

  it('shows backend fieldErrors next to fields when the API rejects', async () => {
    createApplication.mockRejectedValue(
      new ApiError(400, 'Validation failed', { company: 'Company name is too long' }),
    );
    renderForm();
    fireEvent.change(screen.getByLabelText(/Company/), { target: { value: 'Acme' } });
    fireEvent.change(screen.getByLabelText(/Role/), { target: { value: 'Developer' } });
    submit();

    expect(await screen.findByText('Validation failed')).toBeTruthy();
    expect(screen.getByText('Company name is too long')).toBeTruthy();
  });

  it('submits trimmed values with blanks as null and navigates to the list', async () => {
    createApplication.mockResolvedValue({ id: 1 });
    renderForm();
    fireEvent.change(screen.getByLabelText(/Company/), { target: { value: '  Acme  ' } });
    fireEvent.change(screen.getByLabelText(/Role/), { target: { value: 'Developer' } });
    submit();

    expect(await screen.findByText('Applications list')).toBeTruthy();
    expect(createApplication).toHaveBeenCalledWith(
      expect.objectContaining({
        company: 'Acme',
        role: 'Developer',
        location: null,
        jobUrl: null,
        salaryMin: null,
        salaryMax: null,
        status: 'APPLIED',
      }),
    );
  });
});
