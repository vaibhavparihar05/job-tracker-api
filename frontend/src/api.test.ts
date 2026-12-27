import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, UNAUTHORIZED_EVENT, api, tokenStore } from './api';
import type { AuthResponse } from './types';

const auth: AuthResponse = {
  token: 'test-token',
  tokenType: 'Bearer',
  expiresInMs: 60_000,
  userId: 1,
  fullName: 'Test User',
  email: 'test@example.com',
  role: 'USER',
};

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

beforeEach(() => {
  sessionStorage.clear();
  vi.restoreAllMocks();
});

afterEach(() => {
  vi.useRealTimers();
});

describe('tokenStore', () => {
  it('saves and returns a token before expiry, with the user profile', () => {
    const user = tokenStore.save(auth);
    expect(user).toEqual({
      userId: 1,
      fullName: 'Test User',
      email: 'test@example.com',
      role: 'USER',
    });
    expect(tokenStore.get()).toBe('test-token');
    expect(tokenStore.user()?.email).toBe('test@example.com');
  });

  it('treats an expired token as logged out and clears storage', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-27T10:00:00Z'));
    tokenStore.save({ ...auth, expiresInMs: 1_000 });
    expect(tokenStore.get()).toBe('test-token');

    vi.setSystemTime(new Date('2026-12-27T10:00:02Z'));
    expect(tokenStore.get()).toBeNull();
    expect(tokenStore.user()).toBeNull();
    expect(sessionStorage.length).toBe(0);
  });

  it('returns null when no expiry was stored (tampered/partial session)', () => {
    sessionStorage.setItem('job-tracker.token', 'orphan');
    expect(tokenStore.get()).toBeNull();
    expect(sessionStorage.getItem('job-tracker.token')).toBeNull();
  });
});

describe('api client auth handling', () => {
  it('sends the Bearer token and parses a successful response', async () => {
    tokenStore.save(auth);
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse(200, { totalApplications: 3, byStatus: {}, followUpsDue: 1 }));
    vi.stubGlobal('fetch', fetchMock);

    const stats = await api.stats();
    expect(stats.totalApplications).toBe(3);
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer test-token');
  });

  it('on 401 with a token: clears the session, fires unauthorized, throws ApiError', async () => {
    tokenStore.save(auth);
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(401, { message: 'Token expired', fieldErrors: {} })),
    );
    const onUnauthorized = vi.fn();
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);

    await expect(api.stats()).rejects.toMatchObject({ status: 401, message: 'Token expired' });
    expect(tokenStore.get()).toBeNull();
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  });

  it('on 401 without a token (bad login): no unauthorized event, error still thrown', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(401, { message: 'Invalid credentials' })),
    );
    const onUnauthorized = vi.fn();
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);

    await expect(api.login('test@example.com', 'wrong')).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).not.toHaveBeenCalled();
    window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  });

  it('propagates backend fieldErrors for form display', async () => {
    tokenStore.save(auth);
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(400, {
          message: 'Validation failed',
          fieldErrors: { company: 'Company is required' },
        }),
      ),
    );

    const error = await api
      .createApplication({
        company: '',
        role: 'Dev',
        location: null,
        jobUrl: null,
        status: 'APPLIED',
        appliedDate: null,
        followUpDate: null,
        salaryMin: null,
        salaryMax: null,
        notes: null,
      })
      .catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).fieldErrors).toEqual({ company: 'Company is required' });
  });

  it('maps a network failure to a friendly ApiError with status 0', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('fetch failed')));
    await expect(api.stats()).rejects.toMatchObject({ status: 0 });
  });
});
describe('csv export/import client', () => {
  it('importCsv posts multipart form data with the dryRun flag and no JSON content type', async () => {
    tokenStore.save(auth);
    const fetchMock = vi.fn().mockResolvedValue(
      jsonResponse(200, { dryRun: true, totalRows: 1, imported: 1, skippedDuplicates: 0, errors: [] }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const file = new File(['company,role\nAcme,Dev\n'], 'apps.csv', { type: 'text/csv' });

    const report = await api.importCsv(file, true);

    expect(report.imported).toBe(1);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/applications/import?dryRun=true');
    expect(init.method).toBe('POST');
    expect(init.body).toBeInstanceOf(FormData);
    expect((init.body as FormData).get('file')).toBe(file);
    expect((init.headers as Record<string, string>)['Content-Type']).toBeUndefined();
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer test-token');
  });

  it('exportCsv downloads the blob as job-applications.csv', async () => {
    tokenStore.save(auth);
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response('company,role\r\nAcme,Dev\r\n', {
          status: 200,
          headers: { 'Content-Type': 'text/csv' },
        }),
      ),
    );
    const createObjectURL = vi.fn(() => 'blob:mock');
    const revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', { ...URL, createObjectURL, revokeObjectURL });
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);

    await api.exportCsv();

    expect(createObjectURL).toHaveBeenCalledTimes(1);
    expect(click).toHaveBeenCalledTimes(1);
    const link = document.querySelector('a[download="job-applications.csv"]');
    expect(link).toBeNull(); // removed after clicking
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:mock');
  });
});

describe('status history client', () => {
  it('GETs the history endpoint and returns entries', async () => {
    tokenStore.save(auth);
    const entries = [
      { id: 1, applicationId: 7, fromStatus: null, toStatus: 'APPLIED', changedAt: '2026-12-20T10:00:00Z' },
    ];
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(200, entries));
    vi.stubGlobal('fetch', fetchMock);

    await expect(api.applicationHistory(7)).resolves.toEqual(entries);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toContain('/api/applications/7/history');
    expect(init.method ?? 'GET').toBe('GET');
  });
});

describe('reminders client', () => {
  it('GETs the reminders digest with the bearer token', async () => {
    tokenStore.save(auth);
    const fetchMock = vi.fn(async () =>
      jsonResponse(200, { overdueCount: 1, suggestedActions: ['Follow up'] }),
    );
    vi.stubGlobal('fetch', fetchMock);

    const result = await api.reminders();

    expect(result.overdueCount).toBe(1);
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/applications/reminders',
      expect.objectContaining({
        headers: expect.objectContaining({ Authorization: 'Bearer test-token' }),
      }),
    );
  });
});
