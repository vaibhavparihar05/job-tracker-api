// Mirrors the backend DTOs exactly (see ../src/main/java/com/vaibhav/jobtracker).
export const STATUSES = [
  'APPLIED',
  'SCREENING',
  'INTERVIEW',
  'OFFER',
  'REJECTED',
  'WITHDRAWN',
] as const;

export type ApplicationStatus = (typeof STATUSES)[number];

export const STATUS_LABELS: Record<ApplicationStatus, string> = {
  APPLIED: 'Applied',
  SCREENING: 'Screening',
  INTERVIEW: 'Interview',
  OFFER: 'Offer',
  REJECTED: 'Rejected',
  WITHDRAWN: 'Withdrawn',
};

/** Statuses the backend treats as closed for follow-up purposes. */
export const CLOSED_STATUSES: ReadonlySet<ApplicationStatus> = new Set([
  'OFFER',
  'REJECTED',
  'WITHDRAWN',
]);

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  userId: number;
  fullName: string;
  email: string;
  role: string;
}

export interface JobApplication {
  id: number;
  company: string;
  role: string;
  location: string | null;
  jobUrl: string | null;
  status: ApplicationStatus;
  appliedDate: string | null; // ISO LocalDate, e.g. 2026-12-27
  followUpDate: string | null;
  salaryMin: number | null;
  salaryMax: number | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

/** JobApplicationRequest; optional fields are sent as null when blank. */
export interface JobApplicationInput {
  company: string;
  role: string;
  location: string | null;
  jobUrl: string | null;
  status: ApplicationStatus;
  appliedDate: string | null;
  followUpDate: string | null;
  salaryMin: number | null;
  salaryMax: number | null;
  notes: string | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface StatsResponse {
  totalApplications: number;
  byStatus: Partial<Record<ApplicationStatus, number>>;
  followUpsDue: number;
}

/** Backend ApiError shape returned for every failure. */
export interface ApiErrorBody {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors: Record<string, string>;
}

/** Backend ImportReport from POST /api/applications/import. */
export interface ImportReport {
  dryRun: boolean;
  totalRows: number;
  /** Rows imported — or, on a dry run, rows that would be imported. */
  imported: number;
  skippedDuplicates: number;
  errors: { row: number; message: string }[];
}
