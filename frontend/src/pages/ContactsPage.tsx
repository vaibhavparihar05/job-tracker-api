import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ApiError, api } from '../api';
import { EmptyState, ErrorState, Loading } from '../components/ui';
import { formatDate, todayIso } from '../format';
import {
  REFERRAL_STATUSES,
  REFERRAL_STATUS_LABELS,
  type Contact,
  type ContactInput,
  type ContactsSummary,
  type JobApplication,
  type ReferralStatus,
} from '../types';

const blankForm = {
  name: '',
  company: '',
  title: '',
  email: '',
  linkedinUrl: '',
  relationship: '',
  referralStatus: 'NOT_ASKED' as ReferralStatus,
  lastContactedDate: '',
  followUpDate: '',
  applicationId: '',
  notes: '',
};

type FormState = typeof blankForm;

function toInput(form: FormState): ContactInput {
  const orNull = (value: string) => (value.trim() ? value.trim() : null);
  return {
    name: form.name.trim(),
    company: orNull(form.company),
    title: orNull(form.title),
    email: orNull(form.email),
    linkedinUrl: orNull(form.linkedinUrl),
    relationship: orNull(form.relationship),
    referralStatus: form.referralStatus,
    lastContactedDate: form.lastContactedDate || null,
    followUpDate: form.followUpDate || null,
    applicationId: form.applicationId ? Number(form.applicationId) : null,
    notes: orNull(form.notes),
  };
}

function toForm(contact: Contact): FormState {
  return {
    name: contact.name,
    company: contact.company ?? '',
    title: contact.title ?? '',
    email: contact.email ?? '',
    linkedinUrl: contact.linkedinUrl ?? '',
    relationship: contact.relationship ?? '',
    referralStatus: contact.referralStatus,
    lastContactedDate: contact.lastContactedDate ?? '',
    followUpDate: contact.followUpDate ?? '',
    applicationId: contact.applicationId ? String(contact.applicationId) : '',
    notes: contact.notes ?? '',
  };
}

function isDue(contact: Contact): boolean {
  return (
    contact.followUpDate != null &&
    contact.followUpDate <= todayIso() &&
    contact.referralStatus !== 'DECLINED' &&
    contact.referralStatus !== 'REFERRED'
  );
}

export function ContactsPage() {
  const [summary, setSummary] = useState<ContactsSummary | null>(null);
  const [applications, setApplications] = useState<JobApplication[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [statusFilter, setStatusFilter] = useState<ReferralStatus | ''>('');
  const [search, setSearch] = useState('');
  const [form, setForm] = useState<FormState>(blankForm);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [contacts, apps] = await Promise.all([
        api.contacts(statusFilter, search),
        api.listAllApplications(),
      ]);
      setSummary(contacts);
      setApplications(apps);
    } catch (err) {
      setError(err);
    }
  }, [statusFilter, search]);

  useEffect(() => {
    void load();
  }, [load]);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (!form.name.trim()) {
      setFormError('Name is required.');
      return;
    }
    setBusy(true);
    setFormError(null);
    try {
      if (editingId != null) {
        await api.updateContact(editingId, toInput(form));
        setNotice(`Updated ${form.name.trim()}.`);
      } else {
        await api.createContact(toInput(form));
        setNotice(`Added ${form.name.trim()}.`);
      }
      setForm(blankForm);
      setEditingId(null);
      await load();
    } catch (err) {
      setFormError(
        err instanceof ApiError
          ? Object.values(err.fieldErrors)[0] ?? err.message
          : 'Could not save the contact.',
      );
    } finally {
      setBusy(false);
    }
  }

  async function moveReferral(contact: Contact, status: ReferralStatus) {
    try {
      await api.updateReferralStatus(contact.id, status, todayIso(), contact.followUpDate);
      setNotice(`${contact.name}: ${REFERRAL_STATUS_LABELS[status]}.`);
      await load();
    } catch (err) {
      setError(err);
    }
  }

  async function remove(contact: Contact) {
    if (!window.confirm(`Delete contact ${contact.name}?`)) return;
    try {
      await api.deleteContact(contact.id);
      setNotice(`Deleted ${contact.name}.`);
      if (editingId === contact.id) {
        setEditingId(null);
        setForm(blankForm);
      }
      await load();
    } catch (err) {
      setError(err);
    }
  }

  if (error && !summary) return <ErrorState error={error} onRetry={() => void load()} />;
  if (!summary) return <Loading label="Loading contacts…" />;

  const pipeline = REFERRAL_STATUSES.map(
    (status) => `${REFERRAL_STATUS_LABELS[status]} ${summary.byReferralStatus[status] ?? 0}`,
  ).join(' · ');

  return (
    <section>
      <div className="page-head">
        <h1>Contacts &amp; referrals</h1>
      </div>
      <p className="muted">
        {pipeline} · follow-ups due {summary.followUpsDue} · linked to an application{' '}
        {summary.linkedToApplication}
      </p>
      <p className="muted">{summary.note}</p>
      {notice && (
        <p className="state" role="status">
          {notice}
        </p>
      )}
      {error != null && <ErrorState error={error} />}

      <div className="card">
        <div className="form-grid">
          <label>
            Filter by referral status
            <select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as ReferralStatus | '')}
            >
              <option value="">All statuses</option>
              {REFERRAL_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {REFERRAL_STATUS_LABELS[status]}
                </option>
              ))}
            </select>
          </label>
          <label>
            Search contacts
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Name, company or title"
            />
          </label>
        </div>
      </div>

      {summary.contacts.length === 0 ? (
        <EmptyState title="No contacts yet">
          <p className="muted">
            Add recruiters, employees or mentors below and track referral asks and follow-ups.
          </p>
        </EmptyState>
      ) : (
        <ul className="app-list">
          {summary.contacts.map((contact) => (
            <li key={contact.id} className="card">
              <div className="app-summary-head">
                <span className="app-company">{contact.name}</span>
                <span className="badge badge-screening">
                  {REFERRAL_STATUS_LABELS[contact.referralStatus]}
                </span>
                {isDue(contact) && <span className="badge badge-rejected">Follow-up due</span>}
              </div>
              <p className="app-role">
                {[contact.title, contact.company].filter(Boolean).join(' · ') || '—'}
              </p>
              <p className="app-meta">
                {contact.relationship && <span>{contact.relationship}</span>}
                {contact.email && <span>{contact.email}</span>}
                {contact.linkedinUrl && (
                  <a href={contact.linkedinUrl} target="_blank" rel="noreferrer">
                    LinkedIn
                  </a>
                )}
                {contact.lastContactedDate && (
                  <span>Last contacted {formatDate(contact.lastContactedDate)}</span>
                )}
                {contact.followUpDate && (
                  <span>Follow up {formatDate(contact.followUpDate)}</span>
                )}
                {contact.applicationId && (
                  <Link to={`/applications/${contact.applicationId}/edit`}>
                    {contact.applicationCompany} — {contact.applicationRole}
                  </Link>
                )}
              </p>
              {contact.notes && <p className="muted">{contact.notes}</p>}
              <div className="form-grid">
                <label>
                  Referral status for {contact.name}
                  <select
                    value={contact.referralStatus}
                    onChange={(e) => void moveReferral(contact, e.target.value as ReferralStatus)}
                  >
                    {REFERRAL_STATUSES.map((status) => (
                      <option key={status} value={status}>
                        {REFERRAL_STATUS_LABELS[status]}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
              <p>
                <button
                  type="button"
                  className="button button-secondary button-small"
                  onClick={() => {
                    setEditingId(contact.id);
                    setForm(toForm(contact));
                  }}
                >
                  Edit {contact.name}
                </button>{' '}
                <button
                  type="button"
                  className="button button-secondary button-small"
                  onClick={() => void remove(contact)}
                >
                  Delete {contact.name}
                </button>
              </p>
            </li>
          ))}
        </ul>
      )}

      <form className="card" onSubmit={(e) => void submit(e)}>
        <h2>{editingId != null ? 'Edit contact' : 'Add a contact'}</h2>
        {formError && (
          <p className="state state-error" role="alert">
            {formError}
          </p>
        )}
        <div className="form-grid">
          <label>
            Name
            <input
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              required
            />
          </label>
          <label>
            Company
            <input
              value={form.company}
              onChange={(e) => setForm({ ...form, company: e.target.value })}
            />
          </label>
          <label>
            Title
            <input
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
            />
          </label>
          <label>
            Email
            <input
              type="email"
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
            />
          </label>
          <label>
            LinkedIn URL
            <input
              type="url"
              value={form.linkedinUrl}
              onChange={(e) => setForm({ ...form, linkedinUrl: e.target.value })}
              placeholder="https://linkedin.com/in/…"
            />
          </label>
          <label>
            Relationship
            <input
              value={form.relationship}
              onChange={(e) => setForm({ ...form, relationship: e.target.value })}
              placeholder="LinkedIn connection, college senior…"
            />
          </label>
          <label>
            Referral status
            <select
              value={form.referralStatus}
              onChange={(e) =>
                setForm({ ...form, referralStatus: e.target.value as ReferralStatus })
              }
            >
              {REFERRAL_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {REFERRAL_STATUS_LABELS[status]}
                </option>
              ))}
            </select>
          </label>
          <label>
            Linked application
            <select
              value={form.applicationId}
              onChange={(e) => setForm({ ...form, applicationId: e.target.value })}
            >
              <option value="">Not linked</option>
              {applications.map((app) => (
                <option key={app.id} value={app.id}>
                  {app.company} — {app.role}
                </option>
              ))}
            </select>
          </label>
          <label>
            Last contacted
            <input
              type="date"
              value={form.lastContactedDate}
              onChange={(e) => setForm({ ...form, lastContactedDate: e.target.value })}
            />
          </label>
          <label>
            Follow-up date
            <input
              type="date"
              value={form.followUpDate}
              onChange={(e) => setForm({ ...form, followUpDate: e.target.value })}
            />
          </label>
        </div>
        <label>
          Notes
          <textarea
            value={form.notes}
            onChange={(e) => setForm({ ...form, notes: e.target.value })}
            rows={3}
          />
        </label>
        <p>
          <button type="submit" className="button button-primary" disabled={busy}>
            {editingId != null ? 'Save contact' : 'Add contact'}
          </button>{' '}
          {editingId != null && (
            <button
              type="button"
              className="button button-secondary"
              onClick={() => {
                setEditingId(null);
                setForm(blankForm);
              }}
            >
              Cancel edit
            </button>
          )}
        </p>
      </form>
    </section>
  );
}
