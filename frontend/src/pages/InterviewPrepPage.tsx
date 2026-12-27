import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api } from '../api';
import { EmptyState, ErrorState, Loading } from '../components/ui';
import {
  QUESTION_CATEGORIES,
  QUESTION_CATEGORY_LABELS,
  type InterviewQuestion,
  type PrepSummary,
  type QuestionCategory,
} from '../types';

type CategoryFilter = QuestionCategory | 'ALL';

export function InterviewPrepPage() {
  const { id } = useParams();
  const applicationId = Number(id);
  const [summary, setSummary] = useState<PrepSummary | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [filter, setFilter] = useState<CategoryFilter>('ALL');

  // New-question form
  const [category, setCategory] = useState<QuestionCategory>('TECHNICAL');
  const [question, setQuestion] = useState('');
  const [answerNotes, setAnswerNotes] = useState('');
  const [confidence, setConfidence] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  // New checklist item
  const [newItem, setNewItem] = useState('');

  const load = useCallback(async () => {
    setError(null);
    try {
      setSummary(await api.prepSummary(applicationId));
    } catch (err) {
      setError(err);
    }
  }, [applicationId]);

  useEffect(() => {
    void load();
  }, [load]);

  async function run(action: () => Promise<unknown>, success: string) {
    setNotice(null);
    try {
      await action();
      setNotice(success);
      await load();
    } catch (err) {
      setError(err);
    }
  }

  async function addQuestion(event: React.FormEvent) {
    event.preventDefault();
    setFormError(null);
    if (!question.trim()) {
      setFormError('Question is required.');
      return;
    }
    const confidenceValue = confidence === '' ? null : Number(confidence);
    if (confidenceValue !== null && (confidenceValue < 1 || confidenceValue > 5)) {
      setFormError('Confidence must be between 1 and 5.');
      return;
    }
    setSaving(true);
    try {
      await api.createPrepQuestion(applicationId, {
        category,
        question: question.trim(),
        answerNotes: answerNotes.trim() || null,
        confidence: confidenceValue,
        practiced: false,
      });
      setQuestion('');
      setAnswerNotes('');
      setConfidence('');
      setNotice('Question added to the bank.');
      await load();
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not add the question.');
    } finally {
      setSaving(false);
    }
  }

  function togglePracticed(q: InterviewQuestion) {
    void run(
      () =>
        api.updatePrepQuestion(applicationId, q.id, {
          category: q.category,
          question: q.question,
          answerNotes: q.answerNotes,
          confidence: q.confidence,
          practiced: !q.practiced,
        }),
      q.practiced ? 'Marked as not practiced.' : 'Marked as practiced. Nice work.',
    );
  }

  if (error && !summary) return <ErrorState error={error} onRetry={() => void load()} />;
  if (!summary) return <Loading label="Loading interview prep…" />;

  const visibleQuestions =
    filter === 'ALL'
      ? summary.questions
      : summary.questions.filter((q) => q.category === filter);
  const checklistPercent =
    summary.checklistTotal === 0
      ? 0
      : Math.round((summary.checklistDone / summary.checklistTotal) * 100);

  return (
    <>
      <div className="page-head">
        <h1>
          Interview prep — {summary.company}
        </h1>
        <Link to={`/applications/${applicationId}/edit`} className="button button-secondary">
          Back to application
        </Link>
      </div>
      <p className="muted">
        {summary.role} · {summary.questions.length} questions · {summary.practicedCount}{' '}
        practiced
        {summary.averageConfidence !== null &&
          ` · average confidence ${summary.averageConfidence.toFixed(1)}/5 (rated questions only)`}
        {' · '}checklist {summary.checklistDone}/{summary.checklistTotal} ({checklistPercent}%)
      </p>
      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}
      {error !== null && summary && <ErrorState error={error} onRetry={() => void load()} />}

      <section className="card" aria-labelledby="checklist-heading">
        <div className="section-head">
          <h2 id="checklist-heading">Prep checklist</h2>
          <button
            type="button"
            className="button button-secondary button-small"
            onClick={() =>
              void run(() => api.seedDefaultChecklist(applicationId), 'Standard checklist ready.')
            }
          >
            Add standard checklist
          </button>
        </div>
        {summary.checklist.length === 0 ? (
          <EmptyState title="No checklist yet">
            <p>Add the standard checklist, or write your own items below.</p>
          </EmptyState>
        ) : (
          <ul className="prep-checklist">
            {summary.checklist.map((item) => (
              <li key={item.id}>
                <label>
                  <input
                    type="checkbox"
                    checked={item.done}
                    onChange={() =>
                      void run(
                        () => api.toggleChecklistItem(applicationId, item.id),
                        item.done ? 'Checklist item reopened.' : 'Checklist item done.',
                      )
                    }
                  />{' '}
                  <span className={item.done ? 'prep-done' : undefined}>{item.label}</span>
                </label>
                <button
                  type="button"
                  className="button button-danger button-small"
                  aria-label={`Delete checklist item ${item.label}`}
                  onClick={() =>
                    void run(
                      () => api.deleteChecklistItem(applicationId, item.id),
                      'Checklist item deleted.',
                    )
                  }
                >
                  Delete
                </button>
              </li>
            ))}
          </ul>
        )}
        <form
          className="prep-inline-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (!newItem.trim()) return;
            const label = newItem.trim();
            setNewItem('');
            void run(() => api.createChecklistItem(applicationId, label), 'Checklist item added.');
          }}
        >
          <div className="field">
            <label htmlFor="new-checklist-item">New checklist item</label>
            <input
              id="new-checklist-item"
              value={newItem}
              maxLength={300}
              onChange={(event) => setNewItem(event.target.value)}
              placeholder="e.g. Mock interview with a friend"
            />
          </div>
          <button type="submit" className="button button-secondary">
            Add item
          </button>
        </form>
      </section>

      <section className="card" aria-labelledby="questions-heading">
        <div className="section-head">
          <h2 id="questions-heading">Question bank</h2>
          <div className="field">
            <label htmlFor="category-filter">Filter by category</label>
            <select
              id="category-filter"
              value={filter}
              onChange={(event) => setFilter(event.target.value as CategoryFilter)}
            >
              <option value="ALL">All ({summary.questions.length})</option>
              {QUESTION_CATEGORIES.map((c) => (
                <option key={c} value={c}>
                  {QUESTION_CATEGORY_LABELS[c]} ({summary.questionsByCategory[c] ?? 0})
                </option>
              ))}
            </select>
          </div>
        </div>

        {visibleQuestions.length === 0 ? (
          <EmptyState title="No questions here yet">
            <p>Add likely questions below, with your answer notes and confidence.</p>
          </EmptyState>
        ) : (
          <ul className="prep-questions">
            {visibleQuestions.map((q) => (
              <li key={q.id} className="prep-question">
                <p>
                  <span className="badge">{QUESTION_CATEGORY_LABELS[q.category]}</span>{' '}
                  <strong>{q.question}</strong>
                </p>
                {q.answerNotes && <p className="muted">{q.answerNotes}</p>}
                <p className="muted">
                  {q.confidence !== null ? `Confidence ${q.confidence}/5` : 'Not rated yet'}
                  {' · '}
                  {q.practiced ? 'Practiced' : 'Not practiced'}
                </p>
                <div className="form-actions">
                  <button
                    type="button"
                    className="button button-secondary button-small"
                    onClick={() => togglePracticed(q)}
                  >
                    {q.practiced ? 'Mark not practiced' : 'Mark practiced'}
                  </button>
                  <button
                    type="button"
                    className="button button-danger button-small"
                    aria-label={`Delete question ${q.question}`}
                    onClick={() =>
                      void run(
                        () => api.deletePrepQuestion(applicationId, q.id),
                        'Question deleted.',
                      )
                    }
                  >
                    Delete
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}

        <form onSubmit={addQuestion} noValidate>
          <h3>Add a question</h3>
          {formError && (
            <p className="form-error" role="alert">
              {formError}
            </p>
          )}
          <div className="form-grid">
            <div className="field">
              <label htmlFor="question-category">Category</label>
              <select
                id="question-category"
                value={category}
                onChange={(event) => setCategory(event.target.value as QuestionCategory)}
              >
                {QUESTION_CATEGORIES.map((c) => (
                  <option key={c} value={c}>
                    {QUESTION_CATEGORY_LABELS[c]}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="question-confidence">Confidence (1–5, optional)</label>
              <input
                id="question-confidence"
                type="number"
                min={1}
                max={5}
                value={confidence}
                onChange={(event) => setConfidence(event.target.value)}
              />
            </div>
          </div>
          <div className="field">
            <label htmlFor="question-text">Question</label>
            <input
              id="question-text"
              value={question}
              maxLength={500}
              onChange={(event) => setQuestion(event.target.value)}
              placeholder="e.g. Explain dependency injection in Spring"
            />
          </div>
          <div className="field">
            <label htmlFor="question-notes">Answer notes (optional)</label>
            <textarea
              id="question-notes"
              rows={3}
              maxLength={5000}
              value={answerNotes}
              onChange={(event) => setAnswerNotes(event.target.value)}
              placeholder="Key points, examples, links to revise…"
            />
          </div>
          <button type="submit" className="button button-primary" disabled={saving}>
            {saving ? 'Adding…' : 'Add question'}
          </button>
        </form>
        <p className="hint">{summary.note}</p>
      </section>
    </>
  );
}
