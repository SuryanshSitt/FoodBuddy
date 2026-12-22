import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import type { IntakeDay, IntakeEntry, IntakeTotals } from '../api/intake';
import { useAuth } from '../components/AuthProvider';
import { browserTimezone, localCalendarDate } from '../utils/localDate';

function NutrientTotals({ totals }: { totals: IntakeTotals }) {
  return <dl className="batch-details diary-totals">
    <div><dt>Protein</dt><dd>{totals.protein} g</dd></div>
    <div><dt>Carbohydrate</dt><dd>{totals.carbohydrate} g</dd></div>
    <div><dt>Fat</dt><dd>{totals.fat} g</dd></div>
  </dl>;
}

export function DiaryPage() {
  const { account } = useAuth();
  const [params, setParams] = useSearchParams();
  const timezone = browserTimezone();
  const today = localCalendarDate(account?.household?.timezone ?? timezone);
  const date = params.get('date') || today;
  const [day, setDay] = useState<IntakeDay | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [editing, setEditing] = useState<IntakeEntry | null>(null);
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => { document.title = 'Diary | FoodBuddy'; }, []);
  useEffect(() => {
    const controller = new AbortController();
    setDay(null);
    setLoading(true);
    setLoadError(null);
    apiRequest<IntakeDay>(`/api/intake?date=${encodeURIComponent(date)}`, { signal: controller.signal })
      .then(value => { if (!controller.signal.aborted) setDay(value ?? null); })
      .catch(reason => { if (!controller.signal.aborted) setLoadError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [date, attempt, account?.id]);

  function changeDate(value: string) {
    if (!value) return;
    setEditing(null);
    setFeedback(null);
    setError(null);
    setConflict(false);
    setParams({ date: value });
  }

  function refresh() {
    setEditing(null);
    setError(null);
    setConflict(false);
    setAttempt(value => value + 1);
  }

  async function correct(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editing) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await apiRequest<IntakeEntry>(`/api/intake/${editing.id}`, {
        method: 'PUT',
        json: { portions: editing.portions, consumptionDate: editing.consumptionDate, timezone, expectedRevision: editing.revision },
      });
      if (!updated) throw new Error('No diary entry returned');
      setEditing(null);
      setConflict(false);
      setFeedback('Diary entry updated.');
      if (updated.consumptionDate !== date) setParams({ date: updated.consumptionDate });
      setAttempt(value => value + 1);
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  async function remove(entry: IntakeEntry) {
    if (!window.confirm(`Remove the portion of ${entry.dishName} from your diary?`)) return;
    setBusy(true);
    setError(null);
    try {
      await apiRequest<void>(`/api/intake/${entry.id}?expectedRevision=${entry.revision}`, { method: 'DELETE' });
      setEditing(null);
      setFeedback('Diary entry removed.');
      setAttempt(value => value + 1);
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="recipe-page">
      <h1>Diary</h1>
      <section className="settings-panel">
        <div className="panel-heading"><h2>Daily intake</h2>{account?.household && <Link to="/recipes">Log from a recipe</Link>}</div>
        <div className="form diary-date"><label>Diary date<input type="date" required value={date}
          disabled={busy} onChange={event => changeDate(event.target.value)} /></label></div>
        {loading ? <p role="status">Loading diary…</p>
          : loadError ? <><p role="alert" className="form-error">{loadError}</p><button className="button secondary-button" onClick={refresh}>Try again</button></>
          : day && <NutrientTotals totals={day.totals} />}
      </section>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {error && <p role="alert" className="form-error">{error}</p>}
      {conflict && <button type="button" className="button secondary-button" onClick={refresh}>Reload diary</button>}
      {!loading && !loadError && day && (
        <section className="settings-panel">
          <h2>Meals eaten</h2>
          {day.entries.length === 0 ? <p className="field-hint">No portions logged for this date.</p> : (
            <ul className="batch-list">{day.entries.map(entry => (
              <li key={entry.id}>
                <div className="batch-heading"><strong>{entry.dishName}</strong><span>{entry.portions} {entry.portions === '1' ? 'serving' : 'servings'}</span></div>
                <NutrientTotals totals={entry.totals} />
                {editing?.id === entry.id ? (
                  <form className="form batch-edit-form" onSubmit={correct}>
                    <label>Portion (servings)<input type="number" required min="0.001" max="9999999999999.999" step="0.001"
                      value={editing.portions} disabled={busy} onChange={event => setEditing({ ...editing, portions: event.target.value })} /></label>
                    <label>Consumption date<input type="date" required max={today} value={editing.consumptionDate}
                      disabled={busy} onChange={event => setEditing({ ...editing, consumptionDate: event.target.value })} /></label>
                    <div className="form-actions">
                      <button className="button" type="submit" disabled={busy || conflict}>{busy ? 'Saving…' : 'Save correction'}</button>
                      <button className="text-button" type="button" disabled={busy} onClick={() => { setEditing(null); setError(null); }}>Cancel</button>
                    </div>
                  </form>
                ) : (
                  <div className="form-actions">
                    <button className="text-button" type="button" disabled={busy || conflict} onClick={() => {
                      setEditing({ ...entry }); setError(null); setFeedback(null);
                    }}>Edit portion</button>
                    <button className="text-button" type="button" disabled={busy || conflict} onClick={() => remove(entry)}>Remove portion</button>
                  </div>
                )}
              </li>
            ))}</ul>
          )}
        </section>
      )}
    </div>
  );
}
