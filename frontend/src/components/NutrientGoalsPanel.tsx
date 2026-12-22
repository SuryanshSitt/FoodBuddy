import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { Account } from '../api/account';
import { apiRequest, describeApiError } from '../api/client';
import type { GoalProfile, GoalSet } from '../api/goals';
import type { MacroTotals } from '../api/recipes';
import { browserTimezone } from '../utils/localDate';

const nutrients = [
  { key: 'protein', label: 'Protein' },
  { key: 'carbohydrate', label: 'Carbohydrate' },
  { key: 'fat', label: 'Fat' },
] as const;

function draftFor(history: GoalSet[], date: string): Record<keyof MacroTotals, string> {
  const targets = history.find(goal => goal.effectiveDate <= date)?.targets;
  return { protein: targets?.protein ?? '', carbohydrate: targets?.carbohydrate ?? '', fat: targets?.fat ?? '' };
}

export function NutrientGoalsPanel({ account, requestedDate }: { account: Account; requestedDate: string | null }) {
  const panel = useRef<HTMLElement>(null);
  const [profile, setProfile] = useState<GoalProfile | null>(null);
  const [date, setDate] = useState('');
  const [draft, setDraft] = useState({ protein: '', carbohydrate: '', fat: '' });
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const timezone = browserTimezone();

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    apiRequest<GoalProfile>(`/api/profiles/me?timezone=${encodeURIComponent(timezone)}`, { signal: controller.signal })
      .then(value => {
        if (controller.signal.aborted) return;
        if (!value) throw new Error('Goals unavailable');
        const effectiveDate = requestedDate && /^\d{4}-\d{2}-\d{2}$/.test(requestedDate) && requestedDate >= value.today
          ? requestedDate : value.today;
        setProfile(value);
        setDate(effectiveDate);
        setDraft(draftFor(value.goalHistory, effectiveDate));
      })
      .catch(reason => { if (!controller.signal.aborted) setLoadError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [account.id, account.household?.timezone, requestedDate, timezone, attempt]);

  useEffect(() => {
    if (requestedDate !== null) {
      panel.current?.focus({ preventScroll: true });
      panel.current?.scrollIntoView?.({ block: 'start' });
    }
  }, [requestedDate]);

  function chooseDate(value: string) {
    setDate(value);
    setDraft(draftFor(profile?.goalHistory ?? [], value));
    setError(null);
    setFeedback(null);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setFeedback(null);
    try {
      const updated = await apiRequest<GoalProfile>('/api/profiles/me/nutrient-goals', {
        method: 'PUT', json: { effectiveDate: date, protein: draft.protein || null,
          carbohydrate: draft.carbohydrate || null, fat: draft.fat || null, timezone },
      });
      if (!updated) throw new Error('No goal profile returned');
      setProfile(updated);
      setDraft(draftFor(updated.goalHistory, date));
      setFeedback(`Goals saved effective ${date}.`);
    } catch (reason) {
      setError(describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section id="daily-goals" ref={panel} tabIndex={-1} className="settings-panel">
      <h2>Daily nutrient goals</h2>
      {loading ? <p role="status">Loading goals…</p>
        : loadError ? <><p role="alert" className="form-error">{loadError}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
        : profile && (
          <>
            {feedback && <p role="status" className="form-success">{feedback}</p>}
            {error && <p role="alert" className="form-error">{error}</p>}
            <form className="form" onSubmit={save}>
              <p className="field-hint">Set optional daily targets in grams. Choose today or a later effective date and leave any target blank to unset it.</p>
              <label>Effective date<input type="date" required min={profile.today} value={date} disabled={busy}
                onChange={event => chooseDate(event.target.value)} /></label>
              {nutrients.map(({ key, label }) => (
                <label key={key}>{label} goal (g)<input type="number" min="0.001" max="9999999999999.999" step="0.001"
                  inputMode="decimal" value={draft[key]} disabled={busy} onChange={event => setDraft({ ...draft, [key]: event.target.value })} /></label>
              ))}
              <button className="button" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save goals'}</button>
            </form>
            <h3>Goal history and schedule</h3>
            {profile.goalHistory.length === 0 ? <p className="field-hint">No goals set yet.</p> : (
              <ul className="batch-list">{profile.goalHistory.map(goal => (
                <li key={goal.effectiveDate}>
                  <div className="batch-heading">
                    <strong>Effective {goal.effectiveDate}</strong>
                    {goal.effectiveDate === profile.goals?.effectiveDate && <span className="role-label">Current</span>}
                    {goal.effectiveDate > profile.today && <span className="role-label">Scheduled</span>}
                  </div>
                  <dl className="batch-details">
                    {nutrients.map(({ key, label }) => <div key={key}><dt>{label}</dt><dd>{goal.targets[key] === null ? 'Unset' : `${goal.targets[key]} g`}</dd></div>)}
                  </dl>
                  {goal.effectiveDate >= profile.today && <button type="button" className="text-button" disabled={busy}
                    onClick={() => chooseDate(goal.effectiveDate)}>Edit goals for {goal.effectiveDate}</button>}
                </li>
              ))}</ul>
            )}
          </>
        )}
    </section>
  );
}
