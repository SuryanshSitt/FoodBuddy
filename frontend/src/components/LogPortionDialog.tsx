import { useEffect, useRef, useState, type FormEvent } from 'react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import type { IntakeEntry } from '../api/intake';
import type { MacroProfile } from '../api/recipes';

interface Props {
  title: string;
  profile: MacroProfile;
  today: string;
  onCancel: () => void;
  onLogged: (entry: IntakeEntry) => void;
  onReload: () => void;
}

export function LogPortionDialog({ title, profile, today, onCancel, onLogged, onReload }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [portions, setPortions] = useState('1');
  const [date, setDate] = useState(today);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);

  useEffect(() => {
    const element = dialog.current;
    if (element && !element.open) element.showModal();
    return () => { if (element?.open) element.close(); };
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const entry = await apiRequest<IntakeEntry>('/api/intake', {
        method: 'POST',
        json: { recipeId: profile.recipeId, expectedRecipeRevision: profile.recipeRevision, portions, consumptionDate: date },
      });
      if (!entry) throw new Error('No diary entry returned');
      onLogged(entry);
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  return (
    <dialog ref={dialog} className="settings-panel portion-dialog" aria-labelledby="portion-title"
      onCancel={event => { event.preventDefault(); if (!busy) onCancel(); }}>
      <h2 id="portion-title">Log portion</h2>
      <p><strong>{title}</strong></p>
      <p className="field-hint">Record how many servings you ate.</p>
      <form className="form" onSubmit={submit}>
        {error && <p role="alert" className="form-error">{error}</p>}
        {conflict && <button type="button" className="button secondary-button" onClick={onReload}>Reload latest recipe</button>}
        <label>Portion (servings)<input type="number" min="0.001" max="9999999999999.999" step="0.001"
          inputMode="decimal" value={portions} required autoFocus disabled={busy} onChange={event => setPortions(event.target.value)} /></label>
        <label>Consumption date<input type="date" value={date} max={today} required disabled={busy} onChange={event => setDate(event.target.value)} /></label>
        <div className="form-actions">
          <button type="submit" className="button" disabled={busy || conflict}>{busy ? 'Logging…' : 'Log portion'}</button>
          <button type="button" className="text-button" disabled={busy} onClick={onCancel}>Cancel</button>
        </div>
      </form>
    </dialog>
  );
}
