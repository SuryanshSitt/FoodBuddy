import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { ingredientUnitLabels } from '../api/ingredients';
import type { MacroProfile, RecipeDetails } from '../api/recipes';
import { RecipeEditor } from '../components/RecipeEditor';
import { AvailabilityPreview } from '../components/AvailabilityPreview';
import { CookingSteps } from '../components/CookingSteps';
import { ArrowLeft, Archive, Pencil, Clock, ChartNoAxesColumn } from 'lucide-react';
import { parsePeople } from '../components/PeopleInput';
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
  const [params] = useSearchParams();
  const initialPeople = parsePeople(params.get('people') ?? '') ?? 1;
  const [recipe, setRecipe] = useState<RecipeDetails | null>(null);
  const [people, setPeople] = useState(String(initialPeople));
  const [logging, setLogging] = useState<MacroProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => { setPeople(String(initialPeople)); }, [id, initialPeople]);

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
      setRecipe(updated); setEditing(false); setFeedback('Recipe updated.');
    }} />;

  const selectedPeople = parsePeople(people);
  const canPreview = account?.household && !recipe.archived;

  return (
    <div className="recipe-page recipe-detail">
      <div className="recipe-shortcuts">
        <Link className="back-link" to={selectedPeople && selectedPeople > 1 ? `/recipes?people=${selectedPeople}` : '/recipes'}><ArrowLeft size={18} aria-hidden="true" />Back to recipes</Link>
        {recipe.instructions?.trim() && <a className="back-link jump-steps" href="#instructions-heading">Jump to steps</a>}
      </div>
      <div className="page-heading">
        <div className="recipe-heading">
          <h1>{recipe.title}</h1>
          {recipe.cookingMinutes != null && <div className="recipe-meta">
            <span><Clock size={17} aria-hidden="true" />{recipe.cookingMinutes} min</span>
            {recipe.difficulty && <span><ChartNoAxesColumn size={18} aria-hidden="true" />{recipe.difficulty.toLowerCase()}</span>}
          </div>}
        </div>
        {!recipe.archived && <div className="form-actions">
          <button className="button secondary-button" onClick={archive} disabled={busy || conflict}><Archive size={16} aria-hidden="true" />Archive recipe</button>
          <button className="button" onClick={() => { setEditing(true); setFeedback(null); }} disabled={busy || conflict}><Pencil size={16} aria-hidden="true" />Edit recipe</button>
        </div>}
      </div>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {error && <p role="alert" className="form-error">{error}</p>}
      {conflict && <button className="button secondary-button" onClick={reload}>Reload latest recipe</button>}
      <div className={recipe.instructions ? 'cooking-layout' : undefined}>
      <div className="ingredient-column">
      {!canPreview && <section className="settings-panel">
        <div className="panel-heading"><h2>Base servings: {recipe.baseServings}</h2>{recipe.archived && <span className="role-label">Archived</span>}</div>
        <h3>Ingredients</h3>
        <table className="catalog-table"><thead><tr><th scope="col">Ingredient</th><th scope="col">Quantity</th></tr></thead>
          <tbody>{recipe.ingredients.map(line => <tr key={line.ingredientId}><td>{line.ingredientName}</td><td>{line.quantity} {ingredientUnitLabels[line.unit]}</td></tr>)}</tbody></table>
      </section>}
      {account?.household && <AvailabilityPreview key={`${account.id}-${account.household.id}-${recipe.id}`}
        storageKey={`foodbuddy:cooking:${account.id}:${account.household.id}:${recipe.id}`} recipe={recipe} onReload={reload}
        people={people} onPeopleChange={setPeople} />}
      </div>
      {recipe.instructions && <CookingSteps key={`${recipe.id}-${recipe.revision}`} instructions={recipe.instructions}
        servingHint={canPreview && selectedPeople !== null && selectedPeople !== recipe.baseServings
          ? 'Use the ingredient table for the quantities you need at this serving size.' : undefined} />}
      </div>
      <DishNutrition key={recipe.id} recipe={recipe} people={canPreview ? selectedPeople : recipe.baseServings} onReload={reload}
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
