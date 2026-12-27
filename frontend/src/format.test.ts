import { describe, expect, it } from 'vitest';
import { formatSalary, isFollowUpDue, isFollowUpUpcoming, todayIso } from './format';
import type { JobApplication } from './types';

const base: JobApplication = {
  id: 1,
  company: 'Acme',
  role: 'Developer',
  location: null,
  jobUrl: null,
  status: 'APPLIED',
  appliedDate: '2026-12-01',
  followUpDate: null,
  salaryMin: null,
  salaryMax: null,
  notes: null,
  createdAt: '2026-12-01T00:00:00Z',
  updatedAt: '2026-12-01T00:00:00Z',
};

describe('todayIso', () => {
  it('formats local date as yyyy-mm-dd', () => {
    expect(todayIso(new Date(2026, 11, 27))).toBe('2026-12-27');
    expect(todayIso(new Date(2027, 0, 5))).toBe('2027-01-05');
  });
});

describe('isFollowUpDue (backend stats rule)', () => {
  const today = '2026-12-27';
  it('is due when the date is today or earlier and status is open', () => {
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-27' }, today)).toBe(true);
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-20', status: 'INTERVIEW' }, today)).toBe(true);
  });
  it('is not due for future dates, missing dates or closed statuses', () => {
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-28' }, today)).toBe(false);
    expect(isFollowUpDue(base, today)).toBe(false);
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-20', status: 'REJECTED' }, today)).toBe(false);
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-20', status: 'OFFER' }, today)).toBe(false);
    expect(isFollowUpDue({ ...base, followUpDate: '2026-12-20', status: 'WITHDRAWN' }, today)).toBe(false);
  });
});

describe('isFollowUpUpcoming', () => {
  const today = '2026-12-27';
  it('covers the next 14 days, excluding today and closed statuses', () => {
    expect(isFollowUpUpcoming({ ...base, followUpDate: '2026-12-28' }, today)).toBe(true);
    expect(isFollowUpUpcoming({ ...base, followUpDate: '2027-01-10' }, today)).toBe(true);
    expect(isFollowUpUpcoming({ ...base, followUpDate: '2027-01-11' }, today)).toBe(false);
    expect(isFollowUpUpcoming({ ...base, followUpDate: '2026-12-27' }, today)).toBe(false);
    expect(isFollowUpUpcoming({ ...base, followUpDate: '2026-12-30', status: 'REJECTED' }, today)).toBe(false);
  });
});

describe('formatSalary', () => {
  it('formats ranges and single bounds without inventing a currency', () => {
    expect(formatSalary(400000, 600000)).toContain('–');
    expect(formatSalary(500000, 500000)).not.toContain('–');
    expect(formatSalary(400000, null)).toMatch(/^from /);
    expect(formatSalary(null, 600000)).toMatch(/^up to /);
    expect(formatSalary(null, null)).toBeNull();
  });
});
