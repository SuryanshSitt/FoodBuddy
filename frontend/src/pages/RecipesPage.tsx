import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { apiRequest, describeApiError } from '../api/client';
import type { RecipeCatalog } from '../api/recipes';
import { Pagination } from '../components/Pagination';

export function RecipesPage() {
  const [catalog, setCatalog] = useState<RecipeCatalog | null>(null);
  const [page, setPage] = useState(0);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => { document.title = 'Recipes | FoodBuddy'; }, []);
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

  return (
    <div className="recipe-page">
      <div className="page-heading"><h1>Recipes</h1><div className="form-actions">
        <Link className="button secondary-button button-link" to="/recipes/new">New recipe</Link>
        <Link className="button button-link" to="/recipes/generate">Generate recipe</Link>
      </div></div>
      <section className="settings-panel">
        <label className="checkbox-label"><input type="checkbox" checked={includeArchived} onChange={event => { setIncludeArchived(event.target.checked); setPage(0); }} /> Include archived recipes</label>
        {loading ? <p role="status">Loading recipes…</p> : error ? (
          <><p role="alert" className="form-error">{error}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
        ) : !catalog || catalog.items.length === 0 ? <p className="field-hint">No recipes yet. Create a recipe to get started.</p> : (
          <>
            <ul className="recipe-list">{catalog.items.map(recipe => (
              <li key={recipe.id}>
                <Link to={`/recipes/${recipe.id}`} className="recipe-title">{recipe.title}</Link>
                <span>{recipe.baseServings} {recipe.baseServings === 1 ? 'serving' : 'servings'}{recipe.archived ? ' · Archived' : ''}</span>
              </li>
            ))}</ul>
            <Pagination page={catalog.page} totalPages={catalog.totalPages} onPageChange={setPage} label="Recipe pages" />
          </>
        )}
      </section>
    </div>
  );
}
