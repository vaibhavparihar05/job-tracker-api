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

/** Backend AnalyticsResponse from GET /api/applications/analytics. */
export interface AnalyticsResponse {
  generatedAt: string;
  totalApplications: number;
  funnel: {
    applied: number;
    screening: number;
    interview: number;
    offer: number;
    appliedToScreeningRate: number | null;
    screeningToInterviewRate: number | null;
    interviewToOfferRate: number | null;
    appliedToOfferRate: number | null;
  };
  applicationsPerWeek: { weekStart: string; count: number }[];
  topLocations: { location: string; count: number }[];
  salary: {
    withSalaryMin: number;
    medianSalaryMin: number | null;
    withSalaryMax: number;
    medianSalaryMax: number | null;
    lowestSalaryMin: number | null;
    highestSalaryMax: number | null;
  };
  staleCount: number;
  staleApplications: {
    id: number;
    company: string;
    role: string;
    status: ApplicationStatus;
    updatedAt: string;
    daysSinceUpdate: number;
  }[];
  /** Honest-label note from the backend (history-based funnel; pre-history rows are a floor). */
  note: string;
}

/** Backend StatusHistoryResponse from GET /api/applications/{id}/history. */
export interface StatusHistoryEntry {
  id: number;
  applicationId: number;
  /** Null on the creation entry. */
  fromStatus: ApplicationStatus | null;
  toStatus: ApplicationStatus;
  changedAt: string; // ISO Instant
}

/** Backend RemindersResponse from GET /api/applications/reminders. */
export interface ReminderItem {
  id: number;
  company: string;
  role: string;
  status: ApplicationStatus;
  followUpDate: string | null;
  /** Negative when overdue, 0 due today, positive upcoming, null when undated. */
  daysUntilFollowUp: number | null;
  suggestedAction: string;
}

export interface RemindersResponse {
  generatedAt: string;
  today: string;
  overdueCount: number;
  overdue: ReminderItem[];
  dueTodayCount: number;
  dueToday: ReminderItem[];
  dueNext7DaysCount: number;
  dueNext7Days: ReminderItem[];
  staleCount: number;
  stale: {
    id: number;
    company: string;
    role: string;
    status: ApplicationStatus;
    updatedAt: string;
    daysSinceUpdate: number;
    suggestedAction: string;
  }[];
  interviewStageCount: number;
  interviewStage: ReminderItem[];
  /** Rule-based digest-level suggestions from the backend (no AI). */
  suggestedActions: string[];
  /** Honest-label note: nothing is sent; no interview-date field exists. */
  note: string;
}

export const QUESTION_CATEGORIES = ['BEHAVIORAL', 'TECHNICAL', 'COMPANY'] as const;

export type QuestionCategory = (typeof QUESTION_CATEGORIES)[number];

export const QUESTION_CATEGORY_LABELS: Record<QuestionCategory, string> = {
  BEHAVIORAL: 'Behavioral',
  TECHNICAL: 'Technical',
  COMPANY: 'Company',
};

/** Backend InterviewQuestionResponse. */
export interface InterviewQuestion {
  id: number;
  applicationId: number;
  category: QuestionCategory;
  question: string;
  answerNotes: string | null;
  /** Self-rated 1-5; null until rated. */
  confidence: number | null;
  practiced: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface InterviewQuestionInput {
  category: QuestionCategory;
  question: string;
  answerNotes: string | null;
  confidence: number | null;
  practiced: boolean;
}

/** Backend PrepChecklistItemResponse. */
export interface PrepChecklistItem {
  id: number;
  applicationId: number;
  label: string;
  done: boolean;
  sortOrder: number;
  createdAt: string;
  updatedAt: string;
}

/** Backend PrepSummaryResponse from GET /api/applications/{id}/prep. */
export interface PrepSummary {
  applicationId: number;
  company: string;
  role: string;
  questions: InterviewQuestion[];
  questionsByCategory: Partial<Record<QuestionCategory, number>>;
  practicedCount: number;
  /** Average over rated questions only; null when none rated. */
  averageConfidence: number | null;
  checklist: PrepChecklistItem[];
  checklistDone: number;
  checklistTotal: number;
  /** Honest-label note: confidence/practiced are self-reported. */
  note: string;
}

export const REFERRAL_STATUSES = [
  'NOT_ASKED',
  'ASKED',
  'AGREED',
  'REFERRED',
  'DECLINED',
  'NO_RESPONSE',
] as const;

export type ReferralStatus = (typeof REFERRAL_STATUSES)[number];

export const REFERRAL_STATUS_LABELS: Record<ReferralStatus, string> = {
  NOT_ASKED: 'Not asked yet',
  ASKED: 'Referral asked',
  AGREED: 'Agreed to refer',
  REFERRED: 'Referred',
  DECLINED: 'Declined',
  NO_RESPONSE: 'No response',
};

/** Backend ContactResponse. */
export interface Contact {
  id: number;
  applicationId: number | null;
  applicationCompany: string | null;
  applicationRole: string | null;
  name: string;
  company: string | null;
  title: string | null;
  email: string | null;
  linkedinUrl: string | null;
  relationship: string | null;
  referralStatus: ReferralStatus;
  lastContactedDate: string | null;
  followUpDate: string | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ContactInput {
  name: string;
  company: string | null;
  title: string | null;
  email: string | null;
  linkedinUrl: string | null;
  relationship: string | null;
  referralStatus: ReferralStatus;
  lastContactedDate: string | null;
  followUpDate: string | null;
  applicationId: number | null;
  notes: string | null;
}

/** Backend ContactsSummaryResponse from GET /api/contacts. */
export interface ContactsSummary {
  contacts: Contact[];
  byReferralStatus: Partial<Record<ReferralStatus, number>>;
  followUpsDue: number;
  linkedToApplication: number;
  /** Honest-label note: self-reported; nothing is sent to contacts. */
  note: string;
}
