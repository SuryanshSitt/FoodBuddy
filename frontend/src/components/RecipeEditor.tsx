import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { ingredientUnitLabels, type Ingredient } from '../api/ingredients';
import type { RecipeDetails, RecipeDraft } from '../api/recipes';

interface Props {
  recipe?: RecipeDetails;
  onSaved: (recipe: RecipeDetails) => void;
  onCancel: () => void;
  onReload?: () => void;
}

export function RecipeEditor({ recipe, onSaved, onCancel, onReload }: Props) {
  const [draft, setDraft] = useState<RecipeDraft>(() => recipe ? {
    title: recipe.title, baseServings: String(recipe.baseServings), instructions: recipe.instructions ?? '',
    ingredients: recipe.ingredients.map(line => ({ ingredientId: String(line.ingredientId), quantity: line.quantity })),
  } : { title: '', baseServings: '2', instructions: '', ingredients: [{ ingredientId: '', quantity: '' }] });
  const [catalog, setCatalog] = useState<Ingredient[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => { document.title = `${recipe ? 'Edit recipe' : 'New recipe'} | FoodBuddy`; }, [recipe]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    apiRequest<Ingredient[]>('/api/ingredients', { signal: controller.signal })
      .then(value => { if (!controller.signal.aborted) setCatalog(value ?? []); })
      .catch(reason => { if (!controller.signal.aborted) setLoadError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt]);

  function updateLine(index: number, line: RecipeDraft['ingredients'][number]) {
    setDraft(current => ({ ...current, ingredients: current.ingredients.map((value, i) => i === index ? line : value) }));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const request = {
        title: draft.title.trim(), baseServings: draft.baseServings, instructions: draft.instructions.trim() || null,
        ingredients: draft.ingredients.map(line => ({ ingredientId: Number(line.ingredientId), quantity: line.quantity })),
        ...(recipe ? { expectedRevision: recipe.revision } : {}),
      };
      const saved = await apiRequest<RecipeDetails>(recipe ? `/api/recipes/${recipe.id}` : '/api/recipes', {
        method: recipe ? 'PUT' : 'POST', json: request,
      });
      if (!saved) throw new Error('No recipe was returned.');
      onSaved(saved);
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="recipe-page">
      <h1>{recipe ? 'Edit recipe' : 'New recipe'}</h1>
      <section className="settings-panel recipe-editor">
        {loading ? <p role="status">Loading ingredients…</p> : loadError ? (
          <><p role="alert" className="form-error">{loadError}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
        ) : catalog.length === 0 ? (
          <p className="field-hint">Register ingredients in your <Link to="/pantry">pantry</Link> before creating a recipe.</p>
        ) : (
          <form className="form" onSubmit={submit}>
            {error && <p role="alert" className="form-error">{error}</p>}
            {conflict && onReload && <button type="button" className="button secondary-button" onClick={onReload}>Reload latest recipe</button>}
            <label>Recipe title<input value={draft.title} maxLength={200} required onChange={event => setDraft(current => ({ ...current, title: event.target.value }))} /></label>
            <label>Base servings<input type="number" min="1" max="2147483647" step="1" inputMode="numeric" required value={draft.baseServings}
              onChange={event => setDraft(current => ({ ...current, baseServings: event.target.value }))} /></label>
            <div className="recipe-lines">
              <h2>Ingredients</h2>
              {draft.ingredients.map((line, index) => {
                const selected = catalog.find(item => String(item.id) === line.ingredientId);
                return (
                  <div className="recipe-line" key={index}>
                    <label>Ingredient {index + 1}
                      <select required value={line.ingredientId} onChange={event => updateLine(index, { ingredientId: event.target.value, quantity: '' })}>
                        <option value="" disabled>Choose an ingredient</option>
                        {catalog.filter(item => String(item.id) === line.ingredientId || !draft.ingredients.some(value => value.ingredientId === String(item.id)))
                          .map(item => <option value={item.id} key={item.id}>{item.name} ({ingredientUnitLabels[item.unit]})</option>)}
                      </select>
                    </label>
                    <label>Quantity {index + 1}{selected ? ` (${ingredientUnitLabels[selected.unit]})` : ''}
                      <input type="number" inputMode={selected?.unit === 'PIECE' ? 'numeric' : 'decimal'} required value={line.quantity}
                        min={selected?.unit === 'PIECE' ? '1' : '0.001'} step={selected?.unit === 'PIECE' ? '1' : '0.001'}
                        onChange={event => updateLine(index, { ...line, quantity: event.target.value })} />
                    </label>
                    {draft.ingredients.length > 1 && <button type="button" className="text-button" aria-label={`Remove ingredient ${index + 1}`}
                      onClick={() => setDraft(current => ({ ...current, ingredients: current.ingredients.filter((_, i) => i !== index) }))}>Remove</button>}
                  </div>
                );
              })}
              {draft.ingredients.length < catalog.length && <button type="button" className="button secondary-button" onClick={() => setDraft(current => ({
                ...current, ingredients: [...current.ingredients, { ingredientId: '', quantity: '' }],
              }))}>Add another ingredient</button>}
            </div>
            <label>Instructions (optional)<textarea rows={5} maxLength={12000} value={draft.instructions} onChange={event => setDraft(current => ({ ...current, instructions: event.target.value }))} /></label>
            <button className="button" type="submit" disabled={busy || conflict}>{busy ? 'Saving…' : recipe ? 'Save changes' : 'Save recipe'}</button>
          </form>
        )}
        <button type="button" className="text-button" onClick={onCancel} disabled={busy}>Cancel</button>
      </section>
    </div>
  );
}
