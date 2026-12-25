import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { apiRequest, describeApiError } from '../api/client';
import type { PantrySuggestions, RecipeCatalog, RecipeSummary } from '../api/recipes';
import { Pagination } from '../components/Pagination';
import { PeopleInput, parsePeople } from '../components/PeopleInput';
import { ArrowRight, Bookmark, ChartNoAxesColumn, ChevronDown, Clock, LoaderCircle } from 'lucide-react';
import { RecipeArt } from '../components/RecipeArt';

export function RecipesPage() {
  const [params, setParams] = useSearchParams();
  const people = params.get('people') ?? '1';
  const count = parsePeople(people);
  const [catalog, setCatalog] = useState<RecipeCatalog | null>(null);
  const [page, setPage] = useState(0);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [suggestions, setSuggestions] = useState<PantrySuggestions | null>(null);
  const [suggestionError, setSuggestionError] = useState<string | null>(null);
  const [retry, setRetry] = useState(0);
  const [maxTime, setMaxTime] = useState('ANY');
  const [difficulty, setDifficulty] = useState('ANY');

  useEffect(() => { document.title = 'Recipes | FoodBuddy'; }, []);
  useEffect(() => {
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    async function refresh(force: boolean) {
      try {
        const result = await apiRequest<PantrySuggestions>(`/api/recipes/suggestions?retry=${force}`, {
          method: 'POST', signal: controller.signal,
        });
        if (controller.signal.aborted) return;
        if (!result) throw new Error('Recipe suggestions unavailable');
        setSuggestions(result);
        setSuggestionError(null);
        if (result.status === 'READY') setAttempt(value => value + 1);
        timer = setTimeout(() => refresh(false), result.status === 'GENERATING' ? 2500 : 20000);
      } catch (reason) {
        if (controller.signal.aborted) return;
        setSuggestionError(describeApiError(reason));
        timer = setTimeout(() => refresh(false), 20000);
      }
    }
    void refresh(retry > 0);
    return () => { controller.abort(); if (timer) clearTimeout(timer); };
  }, [retry]);
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    apiRequest<RecipeCatalog>(`/api/recipes?page=${page}&includeArchived=${includeArchived}`, { signal: controller.signal })
      .then(value => { if (!controller.signal.aborted) setCatalog(value ?? null); })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [page, includeArchived, attempt]);

  const filtered = (suggestions?.recipes ?? []).filter(recipe =>
    (maxTime === 'ANY' || (recipe.cookingMinutes != null && recipe.cookingMinutes <= Number(maxTime)))
    && (difficulty === 'ANY' || recipe.difficulty === difficulty));

  function recipeLink(recipe: RecipeSummary, illustrated = false) {
    const search = count && count > 1 && !recipe.archived ? `?people=${count}` : '';
    const content = <>
      {illustrated && <RecipeArt title={recipe.title} />}
      <span className="recipe-copy">
        <strong>{recipe.title}</strong>
        {recipe.archived && <small>{recipe.baseServings} {recipe.baseServings === 1 ? 'serving' : 'servings'} · Archived</small>}
        {illustrated && <small className="recipe-meta">
          {recipe.cookingMinutes != null && <span><Clock size={16} aria-hidden="true" />{recipe.cookingMinutes} min</span>}
          {recipe.difficulty && <span><ChartNoAxesColumn size={17} aria-hidden="true" />{recipe.difficulty.toLowerCase()}</span>}
        </small>}
      </span>
      <ArrowRight className="recipe-arrow" size={19} aria-hidden="true" />
    </>;
    if (count === null && !recipe.archived) return <span className="recipe-title" aria-disabled="true">{content}</span>;
    return <Link to={`/recipes/${recipe.id}${search}`} aria-label={recipe.title} className="recipe-title">{content}</Link>;
  }

  return (
    <div className="recipe-page recipe-browser">
      <div className="page-heading kitchen-banner recipe-banner">
        <h1>Recipes</h1>
        <p>Choose how many people you’re cooking for.</p>
        <PeopleInput value={people} onChange={value => setParams({ people: value }, { replace: true })} />
      </div>
      <section className="suggestions">
        <h2>From your pantry</h2>
        {suggestionError || suggestions?.status === 'FAILED' ? <>
          <p role="alert" className="form-error">{suggestionError || suggestions?.message || 'Recipe suggestions unavailable.'}</p>
          <button type="button" className="button secondary-button" onClick={() => { setSuggestions(null); setRetry(value => value + 1); }}>Retry suggestions</button>
        </> : !suggestions || suggestions.status === 'GENERATING' ? <p className="recipe-loading" role="status"><LoaderCircle aria-hidden="true" />Finding recipes from your pantry…</p>
          : suggestions.status === 'EMPTY' ? <div className="empty-suggestions">
            <p>{suggestions.message}</p><Link className="button button-link secondary-button" to="/pantry">Open pantry <ArrowRight size={17} aria-hidden="true" /></Link>
          </div>
          : <>
            <div className="form-actions recipe-filters">
              <label>Cooking time<select value={maxTime} onChange={event => setMaxTime(event.target.value)}>
                <option value="ANY">Any time</option><option value="15">15 minutes or less</option>
                <option value="30">30 minutes or less</option><option value="60">60 minutes or less</option>
              </select></label>
              <label>Difficulty<select value={difficulty} onChange={event => setDifficulty(event.target.value)}>
                <option value="ANY">Any difficulty</option><option value="EASY">Easy</option>
                <option value="MEDIUM">Medium</option><option value="HARD">Hard</option>
              </select></label>
            </div>
            {filtered.length === 0 ? <p className="field-hint">{suggestions.recipes.length ? 'No recipes match these filters.' : 'No cookable recipes found for the current pantry.'}</p>
              : <ul className="recipe-grid">{filtered.map(recipe => <li key={recipe.id}>{recipeLink(recipe, true)}</li>)}</ul>}
          </>}
      </section>
      <details className="settings-panel saved-recipes">
        <summary><Bookmark size={21} aria-hidden="true" />Saved recipes<ChevronDown size={20} aria-hidden="true" /></summary>
        <label className="checkbox-label"><input type="checkbox" checked={includeArchived} onChange={event => { setIncludeArchived(event.target.checked); setPage(0); }} /> Include archived recipes</label>
        {loading ? <p role="status">Loading recipes…</p> : error ? (
          <><p role="alert" className="form-error">{error}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
        ) : !catalog || catalog.items.length === 0 ? <p className="field-hint">No saved recipes yet.</p> : (
          <>
            <ul className="recipe-list">{catalog.items.map(recipe => (
              <li key={recipe.id}>
                {recipeLink(recipe)}
              </li>
            ))}</ul>
            <Pagination page={catalog.page} totalPages={catalog.totalPages} onPageChange={setPage} label="Recipe pages" />
          </>
        )}
      </details>
    </div>
  );
}
