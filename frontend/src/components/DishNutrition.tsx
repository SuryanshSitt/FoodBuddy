import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import type { MacroProfile, MacroTotals, RecipeDetails } from '../api/recipes';

interface Props {
  recipe: RecipeDetails;
  people: number | null;
  onSaved: (profile: MacroProfile) => void;
  onReload: () => void;
  onLogPortion: (profile: MacroProfile) => void;
}

const nutrients = [
  { key: 'protein', label: 'Protein' },
  { key: 'carbohydrate', label: 'Carbohydrate' },
  { key: 'fat', label: 'Fat' },
] as const;

function NutritionRow({ label, totals }: { label: string; totals: MacroTotals | null }) {
  return <tr>
    <th scope="row">{label}</th>
    {nutrients.map(({ key }) => <td key={key}>{totals?.[key] == null ? 'Unknown' : `${totals[key]} g`}</td>)}
  </tr>;
}

export function DishNutrition({ recipe, people, onSaved, onReload, onLogPortion }: Props) {
  const [profile, setProfile] = useState<MacroProfile | null>(null);
  const [draft, setDraft] = useState<Record<keyof MacroTotals, string> | null>(null);
  const [editRevision, setEditRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const endpoint = `/api/recipes/${recipe.id}/macros${people === null ? '' : `?people=${people}`}`;

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    apiRequest<MacroProfile>(endpoint, { signal: controller.signal })
      .then(result => {
        if (!controller.signal.aborted) {
          if (!result) throw new Error('Nutrition unavailable');
          setProfile(result);
        }
      })
      .catch(reason => { if (!controller.signal.aborted) setLoadError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [endpoint, recipe.revision, attempt]);

  function edit() {
    if (!profile) return;
    setDraft({ protein: profile.base.protein ?? '', carbohydrate: profile.base.carbohydrate ?? '', fat: profile.base.fat ?? '' });
    setEditRevision(profile.recipeRevision);
    setError(null);
    setConflict(false);
    setFeedback(null);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draft) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await apiRequest<MacroProfile>(endpoint, {
        method: 'PUT',
        json: { protein: draft.protein || null, carbohydrate: draft.carbohydrate || null, fat: draft.fat || null,
          expectedRevision: editRevision },
      });
      if (!updated) throw new Error('No nutrition profile returned');
      setProfile(updated);
      setDraft(null);
      setFeedback('Nutrition saved.');
      onSaved(updated);
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  const stale = profile && profile.recipeRevision !== recipe.revision;
  const selected = people !== null && profile?.people === people ? profile.selected : null;
  return (
    <section className="settings-panel nutrition-panel">
      <div className="panel-heading">
        <h2>Dish nutrition</h2>
        {!recipe.archived && !draft && profile && !loading && !loadError && !stale && (
          <div className="form-actions">
            <button type="button" className="button secondary-button" onClick={edit}>{profile.needsReview ? 'Review nutrition' : 'Edit nutrition'}</button>
            <button type="button" className="button" disabled={!profile.complete || profile.needsReview}
              onClick={() => onLogPortion(profile)}>Log portion</button>
          </div>
        )}
      </div>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {draft ? (
        <form className="form" onSubmit={save}>
          <p className="field-hint">Enter total grams for the full {recipe.baseServings}-serving recipe. Leave a field blank when its value is unknown.</p>
          {profile?.needsReview && <p className="field-hint">Review the previous totals against the current recipe before saving.</p>}
          {error && <p role="alert" className="form-error">{error}</p>}
          {conflict && <button type="button" className="button secondary-button" onClick={onReload}>Reload latest recipe</button>}
          {nutrients.map(({ key, label }) => (
            <label key={key}>{label} (g)
              <input type="number" min="0" max="9999999999999.999" step="0.001" inputMode="decimal" value={draft[key]} disabled={busy}
                onChange={event => setDraft({ ...draft, [key]: event.target.value })} />
            </label>
          ))}
          <div className="form-actions">
            <button type="submit" className="button" disabled={busy || conflict}>{busy ? 'Saving…' : 'Save nutrition'}</button>
            <button type="button" className="text-button" disabled={busy} onClick={() => { setDraft(null); setError(null); }}>Cancel</button>
          </div>
        </form>
      ) : loading ? <p role="status">Loading nutrition…</p>
        : loadError ? <><p role="alert" className="form-error">{loadError}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
        : stale ? <><p role="alert" className="form-error">This recipe changed. Reload the latest version to view nutrition.</p><button className="button secondary-button" onClick={onReload}>Reload latest recipe</button></>
        : profile && (
          <>
            {profile.needsReview ? <p className="form-error">Recipe servings or ingredients changed. Reconfirm the saved macro totals to view scaled nutrition.</p>
              : <p className={profile.complete ? 'form-success' : 'field-hint'}>
                {profile.complete ? 'Nutrition complete.' : 'Nutrition incomplete. Enter all three macros to enable portion logging.'}
              </p>}
            {profile.estimated && <p className="field-hint">Originally estimated by Gemini. Review the values against your ingredients.</p>}
            <table className="catalog-table availability-table">
              <thead><tr><th scope="col">Serving size</th>{nutrients.map(({ key, label }) => <th scope="col" key={key}>{label}</th>)}</tr></thead>
              <tbody>
                {(profile.needsReview || profile.baseServings !== 1) &&
                  <NutritionRow label={profile.needsReview ? `Previous totals${profile.reviewedBaseServings === null ? '' : ` (${profile.reviewedBaseServings} servings)`}` : `Base (${profile.baseServings} servings)`} totals={profile.baseDisplay} />}
                {!profile.needsReview && <>
                  <NutritionRow label="One serving" totals={profile.perServing} />
                  {selected && people !== 1 && <NutritionRow label={`Selected (${people} people)`} totals={selected} />}
                </>}
              </tbody>
            </table>
            {!profile.needsReview && people === null && <p className="field-hint">Enter a valid number of people to view the selected totals.</p>}
          </>
        )}
    </section>
  );
}
