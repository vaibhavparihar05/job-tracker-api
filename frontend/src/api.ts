import type {
  AnalyticsResponse,
  ApiErrorBody,
  ApplicationStatus,
  AuthResponse,
  JobApplication,
  ImportReport,
  JobApplicationInput,
  PageResponse,
  RemindersResponse,
  InterviewQuestion,
  InterviewQuestionInput,
  PrepChecklistItem,
  PrepSummary,
  Contact,
  ContactInput,
  ContactsSummary,
  ReferralStatus,
  StatsResponse,
  StatusHistoryEntry,
} from './types';

const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') ?? '';

const TOKEN_KEY = 'job-tracker.token';
const USER_KEY = 'job-tracker.user';
const EXPIRY_KEY = 'job-tracker.token-expiry';

export interface StoredUser {
  userId: number;
  fullName: string;
  email: string;
  role: string;
}

/**
 * The JWT lives in sessionStorage (cleared when the tab closes) rather than
 * localStorage, to keep its exposure window short. It is never logged.
 */
export const tokenStore = {
  get(): string | null {
    const expiry = Number(sessionStorage.getItem(EXPIRY_KEY) ?? 0);
    if (!expiry || Date.now() >= expiry) {
      this.clear();
      return null;
    }
    return sessionStorage.getItem(TOKEN_KEY);
  },
  user(): StoredUser | null {
    if (!this.get()) return null;
    try {
      const raw = sessionStorage.getItem(USER_KEY);
      return raw ? (JSON.parse(raw) as StoredUser) : null;
    } catch {
      return null;
    }
  },
  save(auth: AuthResponse): StoredUser {
    const user: StoredUser = {
      userId: auth.userId,
      fullName: auth.fullName,
      email: auth.email,
      role: auth.role,
    };
    sessionStorage.setItem(TOKEN_KEY, auth.token);
    sessionStorage.setItem(USER_KEY, JSON.stringify(user));
    sessionStorage.setItem(EXPIRY_KEY, String(Date.now() + auth.expiresInMs));
    return user;
  },
  clear(): void {
    sessionStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(USER_KEY);
    sessionStorage.removeItem(EXPIRY_KEY);
  },
};

export class ApiError extends Error {
  readonly status: number;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

/** Fired when the API rejects our token, so the app can return to login. */
export const UNAUTHORIZED_EVENT = 'job-tracker:unauthorized';

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = tokenStore.get();
  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers: {
        ...(init.body && !(init.body instanceof FormData)
          ? { 'Content-Type': 'application/json' }
          : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...init.headers,
      },
    });
  } catch {
    throw new ApiError(
      0,
      'Could not reach the API. Is the backend running on http://localhost:8080?',
    );
  }

  if (response.status === 204) return undefined as T;

  const body: unknown = await response.json().catch(() => null);
  if (!response.ok) {
    const apiError = body as Partial<ApiErrorBody> | null;
    if (response.status === 401 && token) {
      tokenStore.clear();
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
    }
    throw new ApiError(
      response.status,
      apiError?.message || `Request failed (${response.status})`,
      apiError?.fieldErrors ?? {},
    );
  }
  return body as T;
}

export interface ListParams {
  status?: ApplicationStatus | '';
  search?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export const api = {
  register(fullName: string, email: string, password: string): Promise<AuthResponse> {
    return request('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify({ fullName, email, password }),
    });
  },

  login(email: string, password: string): Promise<AuthResponse> {
    return request('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    });
  },

  listApplications(params: ListParams = {}): Promise<PageResponse<JobApplication>> {
    const query = new URLSearchParams();
    if (params.status) query.set('status', params.status);
    if (params.search?.trim()) query.set('search', params.search.trim());
    query.set('page', String(params.page ?? 0));
    query.set('size', String(params.size ?? 20));
    if (params.sort) query.set('sort', params.sort);
    return request(`/api/applications?${query.toString()}`);
  },

  /** Board/follow-up views need every application; page through the list API. */
  async listAllApplications(): Promise<JobApplication[]> {
    const all: JobApplication[] = [];
    let page = 0;
    for (;;) {
      const result = await api.listApplications({ page, size: 100, sort: 'appliedDate,desc' });
      all.push(...result.content);
      if (result.last || result.content.length === 0) return all;
      page += 1;
    }
  },

  getApplication(id: number): Promise<JobApplication> {
    return request(`/api/applications/${id}`);
  },

  /** Status transitions, oldest first. */
  applicationHistory(id: number): Promise<StatusHistoryEntry[]> {
    return request(`/api/applications/${id}/history`);
  },

  createApplication(input: JobApplicationInput): Promise<JobApplication> {
    return request('/api/applications', { method: 'POST', body: JSON.stringify(input) });
  },

  updateApplication(id: number, input: JobApplicationInput): Promise<JobApplication> {
    return request(`/api/applications/${id}`, { method: 'PUT', body: JSON.stringify(input) });
  },

  updateStatus(id: number, status: ApplicationStatus): Promise<JobApplication> {
    return request(`/api/applications/${id}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    });
  },

  deleteApplication(id: number): Promise<void> {
    return request(`/api/applications/${id}`, { method: 'DELETE' });
  },


  /** Downloads the CSV export (auth header needed, so no plain link). */
  async exportCsv(): Promise<void> {
    const token = tokenStore.get();
    let response: Response;
    try {
      response = await fetch(`${API_BASE}/api/applications/export.csv`, {
        headers: token ? { Authorization: `Bearer ${token}` } : {},
      });
    } catch {
      throw new ApiError(
        0,
        'Could not reach the API. Is the backend running on http://localhost:8080?',
      );
    }
    if (!response.ok) {
      if (response.status === 401 && token) {
        tokenStore.clear();
        window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
      }
      throw new ApiError(response.status, `Export failed (${response.status})`);
    }
    const blob = await response.blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'job-applications.csv';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  },

  importCsv(file: File, dryRun: boolean): Promise<ImportReport> {
    const form = new FormData();
    form.append('file', file);
    return request(`/api/applications/import?dryRun=${dryRun}`, {
      method: 'POST',
      body: form,
    });
  },

  stats(): Promise<StatsResponse> {
    return request('/api/applications/stats');
  },

  analytics(): Promise<AnalyticsResponse> {
    return request('/api/applications/analytics');
  },

  reminders(): Promise<RemindersResponse> {
    return request('/api/applications/reminders');
  },

  /** Interview prep summary (question bank + checklist) for one application. */
  prepSummary(applicationId: number): Promise<PrepSummary> {
    return request(`/api/applications/${applicationId}/prep`);
  },

  createPrepQuestion(
    applicationId: number,
    input: InterviewQuestionInput,
  ): Promise<InterviewQuestion> {
    return request(`/api/applications/${applicationId}/prep/questions`, {
      method: 'POST',
      body: JSON.stringify(input),
    });
  },

  updatePrepQuestion(
    applicationId: number,
    questionId: number,
    input: InterviewQuestionInput,
  ): Promise<InterviewQuestion> {
    return request(`/api/applications/${applicationId}/prep/questions/${questionId}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    });
  },

  deletePrepQuestion(applicationId: number, questionId: number): Promise<void> {
    return request(`/api/applications/${applicationId}/prep/questions/${questionId}`, {
      method: 'DELETE',
    });
  },

  createChecklistItem(applicationId: number, label: string): Promise<PrepChecklistItem> {
    return request(`/api/applications/${applicationId}/prep/checklist`, {
      method: 'POST',
      body: JSON.stringify({ label, done: false }),
    });
  },

  toggleChecklistItem(applicationId: number, itemId: number): Promise<PrepChecklistItem> {
    return request(`/api/applications/${applicationId}/prep/checklist/${itemId}/toggle`, {
      method: 'PATCH',
    });
  },

  deleteChecklistItem(applicationId: number, itemId: number): Promise<void> {
    return request(`/api/applications/${applicationId}/prep/checklist/${itemId}`, {
      method: 'DELETE',
    });
  },

  /** Seeds the standard checklist; idempotent on the backend. */
  seedDefaultChecklist(applicationId: number): Promise<PrepChecklistItem[]> {
    return request(`/api/applications/${applicationId}/prep/checklist/defaults`, {
      method: 'POST',
    });
  },

  /** Contacts with referral-pipeline counts; optional status/search filters. */
  contacts(status?: ReferralStatus | '', search?: string): Promise<ContactsSummary> {
    const query = new URLSearchParams();
    if (status) query.set('status', status);
    if (search?.trim()) query.set('search', search.trim());
    const suffix = query.toString() ? `?${query.toString()}` : '';
    return request(`/api/contacts${suffix}`);
  },

  createContact(input: ContactInput): Promise<Contact> {
    return request('/api/contacts', { method: 'POST', body: JSON.stringify(input) });
  },

  updateContact(id: number, input: ContactInput): Promise<Contact> {
    return request(`/api/contacts/${id}`, { method: 'PUT', body: JSON.stringify(input) });
  },

  updateReferralStatus(
    id: number,
    referralStatus: ReferralStatus,
    lastContactedDate?: string | null,
    followUpDate?: string | null,
  ): Promise<Contact> {
    return request(`/api/contacts/${id}/referral-status`, {
      method: 'PATCH',
      body: JSON.stringify({ referralStatus, lastContactedDate, followUpDate }),
    });
  },

  deleteContact(id: number): Promise<void> {
    return request(`/api/contacts/${id}`, { method: 'DELETE' });
  },
};
