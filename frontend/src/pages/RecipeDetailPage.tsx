import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { ingredientUnitLabels } from '../api/ingredients';
import type { MacroProfile, RecipeDetails } from '../api/recipes';
import { RecipeEditor } from '../components/RecipeEditor';
import { AvailabilityPreview } from '../components/AvailabilityPreview';
import { useAuth } from '../components/AuthProvider';
import { DishNutrition } from '../components/DishNutrition';
import { LogPortionDialog } from '../components/LogPortionDialog';
import { localCalendarDate } from '../utils/localDate';

export function NewRecipePage() {
  const navigate = useNavigate();
  return <RecipeEditor onCancel={() => navigate('/recipes')} onSaved={recipe => navigate(`/recipes/${recipe.id}`)} />;
}

export function RecipeDetailPage() {
  const { account } = useAuth();
  const navigate = useNavigate();
  const { id } = useParams();
  const [recipe, setRecipe] = useState<RecipeDetails | null>(null);
  const [people, setPeople] = useState('');
  const [logging, setLogging] = useState<MacroProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    setConflict(false);
    setEditing(false);
    setFeedback(null);
    setLogging(null);
    setRecipe(null);
    apiRequest<RecipeDetails>(`/api/recipes/${id}`, { signal: controller.signal })
      .then(value => {
        if (!controller.signal.aborted) {
          setRecipe(value ?? null);
          setPeople(String(value?.baseServings ?? ''));
        }
      })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [id, attempt]);

  useEffect(() => {
    if (!editing) document.title = `${recipe?.title ?? 'Recipe'} | FoodBuddy`;
  }, [recipe, editing]);

  async function archive() {
    if (!recipe || !window.confirm(`Archive ${recipe.title}?`)) return;
    setBusy(true);
    setError(null);
    setFeedback(null);
    try {
      const updated = await apiRequest<RecipeDetails>(`/api/recipes/${recipe.id}/archive`, { method: 'POST', json: { expectedRevision: recipe.revision } });
      if (!updated) throw new Error('No recipe was returned.');
      setRecipe(updated);
      setFeedback('Recipe archived.');
    } catch (reason) {
      setError(describeApiError(reason));
      setConflict(reason instanceof ApiError && reason.status === 409);
    } finally {
      setBusy(false);
    }
  }

  function reload() {
    setEditing(false);
    setFeedback(null);
    setAttempt(value => value + 1);
  }

  if (loading) return <p role="status">Loading recipe…</p>;
  if (!recipe) return (
    <section className="settings-panel"><p role="alert" className="form-error">{error || 'Recipe unavailable.'}</p>
      <button className="button secondary-button" onClick={reload}>Try again</button><Link to="/recipes">Back to recipes</Link></section>
  );
  if (editing) return <RecipeEditor key={`${recipe.id}-${recipe.revision}`} recipe={recipe} onCancel={() => setEditing(false)} onReload={reload}
    onSaved={updated => {
      if (updated.baseServings !== recipe.baseServings) setPeople(String(updated.baseServings));
      setRecipe(updated); setEditing(false); setFeedback('Recipe updated.');
    }} />;

  const headcount = Number(people);
  const selectedPeople = people.trim() !== '' && Number.isInteger(headcount) && headcount > 0 && headcount <= 2147483647 ? headcount : null;

  return (
    <div className="recipe-page">
      <Link to="/recipes">Back to recipes</Link>
      <div className="page-heading">
        <h1>{recipe.title}</h1>
        {!recipe.archived && <div className="form-actions">
          <button className="button secondary-button" onClick={archive} disabled={busy || conflict}>Archive recipe</button>
          <button className="button" onClick={() => { setEditing(true); setFeedback(null); }} disabled={busy || conflict}>Edit recipe</button>
        </div>}
      </div>
      {recipe.cookingMinutes != null && <p className="field-hint">{recipe.cookingMinutes} min estimated cooking time · {recipe.difficulty?.toLowerCase()}</p>}
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {error && <p role="alert" className="form-error">{error}</p>}
      {conflict && <button className="button secondary-button" onClick={reload}>Reload latest recipe</button>}
      <section className="settings-panel">
        <div className="panel-heading"><h2>Base servings: {recipe.baseServings}</h2>{recipe.archived && <span className="role-label">Archived</span>}</div>
        <h3>Ingredients</h3>
        <table className="catalog-table"><thead><tr><th scope="col">Ingredient</th><th scope="col">Quantity</th></tr></thead>
          <tbody>{recipe.ingredients.map(line => <tr key={line.ingredientId}><td>{line.ingredientName}</td><td>{line.quantity} {ingredientUnitLabels[line.unit]}</td></tr>)}</tbody></table>
        {recipe.instructions && <><h3>Instructions</h3><p className="recipe-instructions">{recipe.instructions}</p></>}
      </section>
      {account?.household && <AvailabilityPreview key={`${account.id}-${account.household.id}-${recipe.id}`}
        storageKey={`foodbuddy:cooking:${account.id}:${account.household.id}:${recipe.id}`} recipe={recipe} onReload={reload}
        people={people} onPeopleChange={setPeople} />}
      <DishNutrition key={recipe.id} recipe={recipe} people={selectedPeople} onReload={reload}
        onSaved={profile => setRecipe(current => current && ({ ...current, revision: profile.recipeRevision }))}
        onLogPortion={setLogging} />
      {logging && account?.household && <LogPortionDialog title={recipe.title} profile={logging}
        today={localCalendarDate(account.household.timezone)} onCancel={() => setLogging(null)}
        onReload={reload} onLogged={entry => {
          setLogging(null);
          navigate(`/diary?date=${entry.consumptionDate}`);
        }} />}
    </div>
  );
}
