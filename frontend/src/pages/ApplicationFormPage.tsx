import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError, api } from '../api';
import { StatusHistoryTimeline } from '../components/StatusHistoryTimeline';
import { ErrorState, Loading } from '../components/ui';
import { todayIso } from '../format';
import {
  STATUSES,
  STATUS_LABELS,
  type ApplicationStatus,
  type JobApplicationInput,
} from '../types';

interface FormState {
  company: string;
  role: string;
  location: string;
  jobUrl: string;
  status: ApplicationStatus;
  appliedDate: string;
  followUpDate: string;
  salaryMin: string;
  salaryMax: string;
  notes: string;
}

const EMPTY: FormState = {
  company: '',
  role: '',
  location: '',
  jobUrl: '',
  status: 'APPLIED',
  appliedDate: todayIso(),
  followUpDate: '',
  salaryMin: '',
  salaryMax: '',
  notes: '',
};

const blankToNull = (value: string) => (value.trim() ? value.trim() : null);
const numberOrNull = (value: string) => (value.trim() ? Number(value) : null);

/** Client-side mirror of the backend Bean Validation rules, for fast feedback. */
function validate(form: FormState): Record<string, string> {
  const errors: Record<string, string> = {};
  if (!form.company.trim()) errors.company = 'Company is required';
  if (!form.role.trim()) errors.role = 'Role is required';
  if (form.jobUrl.trim() && !/^https?:\/\/.+/.test(form.jobUrl.trim())) {
    errors.jobUrl = 'Job URL must start with http:// or https://';
  }
  const min = numberOrNull(form.salaryMin);
  const max = numberOrNull(form.salaryMax);
  if (min != null && (Number.isNaN(min) || min < 0)) errors.salaryMin = 'Salary minimum cannot be negative';
  if (max != null && (Number.isNaN(max) || max < 0)) errors.salaryMax = 'Salary maximum cannot be negative';
  if (min != null && max != null && max < min) {
    errors.salaryMax = 'Salary maximum must be at least the minimum';
  }
  return errors;
}

export function ApplicationFormPage() {
  const { id } = useParams();
  const isEdit = id != null;
  const navigate = useNavigate();
  const [form, setForm] = useState<FormState>(EMPTY);
  const [loading, setLoading] = useState(isEdit);
  const [loadError, setLoadError] = useState<unknown>(null);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!isEdit) return;
    let cancelled = false;
    api
      .getApplication(Number(id))
      .then((app) => {
        if (cancelled) return;
        setForm({
          company: app.company,
          role: app.role,
          location: app.location ?? '',
          jobUrl: app.jobUrl ?? '',
          status: app.status,
          appliedDate: app.appliedDate ?? '',
          followUpDate: app.followUpDate ?? '',
          salaryMin: app.salaryMin?.toString() ?? '',
          salaryMax: app.salaryMax?.toString() ?? '',
          notes: app.notes ?? '',
        });
      })
      .catch((err: unknown) => {
        if (!cancelled) setLoadError(err);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [id, isEdit]);

  const set = (name: keyof FormState) => (
    e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>,
  ) => setForm((prev) => ({ ...prev, [name]: e.target.value }));

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const errors = validate(form);
    setFieldErrors(errors);
    setError(null);
    if (Object.keys(errors).length > 0) return;

    const input: JobApplicationInput = {
      company: form.company.trim(),
      role: form.role.trim(),
      location: blankToNull(form.location),
      jobUrl: blankToNull(form.jobUrl),
      status: form.status,
      appliedDate: form.appliedDate || null,
      followUpDate: form.followUpDate || null,
      salaryMin: numberOrNull(form.salaryMin),
      salaryMax: numberOrNull(form.salaryMax),
      notes: blankToNull(form.notes),
    };

    setSubmitting(true);
    try {
      if (isEdit) await api.updateApplication(Number(id), input);
      else await api.createApplication(input);
      navigate('/applications');
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Something went wrong. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) return <Loading label="Loading application…" />;
  if (loadError) return <ErrorState error={loadError} />;

  const field = (
    name: keyof FormState,
    label: string,
    input: React.ReactNode,
    hint?: string,
  ) => (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      {input}
      {hint && !fieldErrors[name] && <p className="hint">{hint}</p>}
      {fieldErrors[name] && (
        <p className="field-error" id={`${name}-error`}>
          {fieldErrors[name]}
        </p>
      )}
    </div>
  );

  const textInput = (name: keyof FormState, props: React.InputHTMLAttributes<HTMLInputElement> = {}) => (
    <input
      id={name}
      name={name}
      value={form[name]}
      onChange={set(name)}
      aria-invalid={Boolean(fieldErrors[name])}
      aria-describedby={fieldErrors[name] ? `${name}-error` : undefined}
      {...props}
    />
  );

  return (
    <>
      <div className="page-head">
        <h1>{isEdit ? 'Edit application' : 'Add application'}</h1>
        <Link to="/applications" className="button button-secondary">
          Back to list
        </Link>
      </div>

      <section className="card">
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        <form onSubmit={onSubmit} noValidate>
          <div className="form-grid">
            {field('company', 'Company *', textInput('company', { required: true, maxLength: 150 }))}
            {field('role', 'Role *', textInput('role', { required: true, maxLength: 150 }))}
            {field('location', 'Location', textInput('location', { maxLength: 150 }))}
            {field(
              'jobUrl',
              'Job URL',
              textInput('jobUrl', { type: 'url', maxLength: 1000, placeholder: 'https://…' }),
            )}
            {field(
              'status',
              'Status',
              <select id="status" name="status" value={form.status} onChange={set('status')}>
                {STATUSES.map((s) => (
                  <option key={s} value={s}>
                    {STATUS_LABELS[s]}
                  </option>
                ))}
              </select>,
            )}
            {field('appliedDate', 'Applied date', textInput('appliedDate', { type: 'date' }))}
            {field('followUpDate', 'Follow-up date', textInput('followUpDate', { type: 'date' }))}
            {field(
              'salaryMin',
              'Salary minimum',
              textInput('salaryMin', { type: 'number', min: 0, step: 'any', inputMode: 'decimal' }),
              'Plain number, as stored by the API (no currency).',
            )}
            {field(
              'salaryMax',
              'Salary maximum',
              textInput('salaryMax', { type: 'number', min: 0, step: 'any', inputMode: 'decimal' }),
            )}
          </div>
          {field(
            'notes',
            'Notes',
            <textarea
              id="notes"
              name="notes"
              rows={5}
              maxLength={5000}
              value={form.notes}
              onChange={set('notes')}
              aria-invalid={Boolean(fieldErrors.notes)}
              aria-describedby={fieldErrors.notes ? 'notes-error' : undefined}
            />,
          )}
          <div className="form-actions">
            <button type="submit" className="button button-primary" disabled={submitting}>
              {submitting ? 'Saving…' : isEdit ? 'Save changes' : 'Add application'}
            </button>
            <Link to="/applications" className="button button-secondary">
              Cancel
            </Link>
          </div>
        </form>
      </section>

      {isEdit && (
        <p>
          <Link to={`/applications/${id}/prep`} className="button button-secondary">
            Interview prep
          </Link>
        </p>
      )}
      {isEdit && <StatusHistoryTimeline applicationId={Number(id)} />}
    </>
  );
}
