import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { apiRequest, describeApiError, ApiError } from '../api/client';
import { ingredientUnitLabels, type IngredientUnit } from '../api/ingredients';
import type { GeneratedRecipeDraft, RecipeDetails } from '../api/recipes';

export function GenerateRecipePage() {
  const navigate = useNavigate();
  const [dishName, setDishName] = useState('');
  const [baseServings, setBaseServings] = useState('1');
  const [draft, setDraft] = useState<GeneratedRecipeDraft | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function generate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const result = await apiRequest<GeneratedRecipeDraft>('/api/recipes/generate', {
        method: 'POST', json: { dishName, baseServings },
      });
      if (!result) throw new Error('No draft returned');
      setDraft({
        ...result, baseServings: String(result.baseServings),
        ingredients: result.ingredients.map(line => ({ ...line, quantity: String(line.quantity) })),
        macros: { protein: String(result.macros.protein), carbohydrate: String(result.macros.carbohydrate), fat: String(result.macros.fat) },
      });
    } catch (reason) {
      setError(reason instanceof ApiError && reason.status === 503
        ? 'Gemini is unavailable. Check the backend API key configuration or try again later.' : describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const saved = await apiRequest<RecipeDetails>('/api/recipes/generated', { method: 'POST', json: draft });
      if (!saved) throw new Error('No recipe returned');
      navigate(`/recipes/${saved.id}`);
    } catch (reason) {
      setError(describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  function updateLine(index: number, line: GeneratedRecipeDraft['ingredients'][number]) {
    setDraft(current => current && ({ ...current, ingredients: current.ingredients.map((value, i) => i === index ? line : value) }));
  }

  return (
    <div className="recipe-page">
      <Link to="/recipes">Back to recipes</Link>
      <h1>{draft ? 'Review generated recipe' : 'Generate a recipe'}</h1>
      <section className="settings-panel recipe-editor">
        {error && <p role="alert" className="form-error">{error}</p>}
        {!draft ? (
          <form className="form" onSubmit={generate}>
            <label>Dish name<input required maxLength={160} value={dishName} onChange={event => setDishName(event.target.value)} /></label>
            <label>Base servings<input required type="number" min="1" max="50" step="1" value={baseServings} onChange={event => setBaseServings(event.target.value)} /></label>
            <button className="button" disabled={busy}>{busy ? 'Generating recipe…' : 'Generate with Gemini'}</button>
          </form>
        ) : (
          <form className="form" onSubmit={save}>
            <p className="field-hint">Review ingredient names, quantities, cooking instructions and estimated nutrition. Missing ingredients will be added to your household catalog when you save.</p>
            <label>Recipe title<input required maxLength={200} value={draft.title} onChange={event => setDraft({ ...draft, title: event.target.value })} /></label>
            <label>Base servings<input required type="number" min="1" max="50" step="1" value={draft.baseServings} onChange={event => setDraft({ ...draft, baseServings: event.target.value })} /></label>
            <h2>Ingredients</h2>
            {draft.ingredients.map((line, index) => (
              <div className="recipe-lines" key={index}>
                <label>Ingredient {index + 1}<input required maxLength={100} value={line.name} onChange={event => updateLine(index, { ...line, name: event.target.value })} /></label>
                <div className="recipe-line">
                  <label>Unit {index + 1}<select value={line.unit} onChange={event => updateLine(index, { ...line, unit: event.target.value as IngredientUnit })}>
                    {Object.entries(ingredientUnitLabels).map(([unit, label]) => <option key={unit} value={unit}>{label}</option>)}
                  </select></label>
                  <label>Quantity {index + 1}<input required type="number" min={line.unit === 'PIECE' ? '1' : '0.001'} step={line.unit === 'PIECE' ? '1' : '0.001'} value={line.quantity}
                    onChange={event => updateLine(index, { ...line, quantity: event.target.value })} /></label>
                  {draft.ingredients.length > 1 && <button type="button" className="text-button" onClick={() => setDraft({ ...draft, ingredients: draft.ingredients.filter((_, i) => i !== index) })}>Remove</button>}
                </div>
              </div>
            ))}
            {draft.ingredients.length < 30 && <button type="button" className="button secondary-button" onClick={() => setDraft({ ...draft, ingredients: [...draft.ingredients, { name: '', quantity: '', unit: 'GRAM' }] })}>Add ingredient</button>}
            <label>Instructions<textarea required rows={6} maxLength={12000} value={draft.instructions} onChange={event => setDraft({ ...draft, instructions: event.target.value })} /></label>
            <h2>Estimated macros for the full recipe</h2>
            <p className="field-hint">Check the estimates again if you change servings or ingredients.</p>
            {(['protein', 'carbohydrate', 'fat'] as const).map(macro => (
              <label key={macro}>{macro[0].toUpperCase() + macro.slice(1)} (g)<input required type="number" min="0" step="0.001" value={draft.macros[macro]}
                onChange={event => setDraft({ ...draft, macros: { ...draft.macros, [macro]: event.target.value } })} /></label>
            ))}
            <button className="button" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save reviewed recipe'}</button>
            <button className="text-button" type="button" disabled={busy} onClick={() => { setDraft(null); setError(''); }}>Discard draft</button>
          </form>
        )}
      </section>
    </div>
  );
}
