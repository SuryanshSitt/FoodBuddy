import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels, type Ingredient, type IngredientUnit } from '../api/ingredients';

export function PantryPage() {
  const [ingredients, setIngredients] = useState<Ingredient[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState('');
  const [unit, setUnit] = useState<IngredientUnit>('GRAM');
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  useEffect(() => { document.title = 'Pantry | FoodBuddy'; }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    apiRequest<Ingredient[]>('/api/ingredients', { signal: controller.signal })
      .then(value => { if (!controller.signal.aborted) setIngredients(value ?? []); })
      .catch(error => { if (!controller.signal.aborted) setLoadError(describeApiError(error)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt]);

  async function register(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setFormError(null);
    setFeedback(null);
    try {
      const created = await apiRequest<Ingredient>('/api/ingredients', {
        method: 'POST', json: { name: name.trim(), unit },
      });
      if (!created) throw new Error('No ingredient was returned.');
      setFeedback(`${created.name} registered.`);
      setName('');
      setUnit('GRAM');
      setAdding(false);
      setAttempt(value => value + 1);
    } catch (error) {
      setFormError(describeApiError(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pantry-page">
      <div className="page-heading">
        <h1>Pantry</h1>
        {!adding && <button className="button" onClick={() => { setAdding(true); setFeedback(null); }}>Add ingredient</button>}
      </div>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {adding && (
        <section className="settings-panel narrow-panel">
          <h2>Register ingredient</h2>
          {formError && <p role="alert" className="form-error">{formError}</p>}
          <form className="form" onSubmit={register}>
            <label>Ingredient name
              <input value={name} maxLength={100} required onChange={event => setName(event.target.value)} />
            </label>
            <label>Unit
              <select value={unit} onChange={event => setUnit(event.target.value as IngredientUnit)}>
                <option value="GRAM">Grams (g)</option>
                <option value="MILLILITRE">Millilitres (ml)</option>
                <option value="PIECE">Pieces (pcs)</option>
              </select>
            </label>
            <div className="form-actions">
              <button className="button" type="submit" disabled={busy}>{busy ? 'Registering…' : 'Register ingredient'}</button>
              <button className="text-button" type="button" disabled={busy} onClick={() => { setAdding(false); setFormError(null); }}>Cancel</button>
            </div>
          </form>
        </section>
      )}
      <section className="settings-panel catalog-panel" aria-labelledby="catalog-heading">
        <h2 id="catalog-heading">Ingredients</h2>
        {loading ? <p role="status">Loading ingredients…</p> : loadError ? (
          <>
            <p className="form-error" role="alert">{loadError}</p>
            <button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button>
          </>
        ) : ingredients.length === 0 ? <p className="field-hint">No ingredients yet. Add an ingredient to get started.</p> : (
          <table className="catalog-table">
            <thead><tr><th scope="col">Ingredient</th><th scope="col">Unit</th></tr></thead>
            <tbody>{ingredients.map(ingredient => (
              <tr key={ingredient.id}><td>{ingredient.name}</td><td>{ingredientUnitLabels[ingredient.unit]}</td></tr>
            ))}</tbody>
          </table>
        )}
      </section>
    </div>
  );
}
