import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels, type Ingredient } from '../api/ingredients';
import { findIngredientSuggestions, type CommonIngredient } from '../commonIngredients';

interface IngredientSearchProps {
  onSaved: (ingredient: Ingredient) => void;
  onNew: (ingredient: CommonIngredient, custom: boolean) => void;
  onCancel: () => void;
}

function catalogName(name: string) {
  return name.trim().replace(/\s+/g, ' ').toLowerCase();
}

export function IngredientSearch({ onSaved, onNew, onCancel }: IngredientSearchProps) {
  const [query, setQuery] = useState('');
  const [savedIngredients, setSavedIngredients] = useState<Ingredient[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    apiRequest<Ingredient[]>('/api/ingredients', { signal: controller.signal })
      .then(value => { if (!controller.signal.aborted) setSavedIngredients(value ?? []); })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); });
    return () => controller.abort();
  }, [attempt]);

  const name = query.trim().replace(/\s+/g, ' ');
  const { saved, common } = findIngredientSuggestions(query, savedIngredients ?? []);
  const exactSaved = savedIngredients?.find(item => catalogName(item.name) === catalogName(name));
  const exactCommon = common.find(item => catalogName(item.name) === catalogName(name));

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (exactSaved) onSaved(exactSaved);
    else if (exactCommon && savedIngredients) onNew(exactCommon, false);
  }

  return (
    <form className="form" onSubmit={submit}>
      <label>Search ingredients
        <input value={query} maxLength={100} onChange={event => setQuery(event.target.value)} />
      </label>
      {error ? (
        <>
          <p className="form-error" role="alert">{error}</p>
          <button className="button secondary-button" type="button" onClick={() => { setError(null); setAttempt(value => value + 1); }}>Try again</button>
        </>
      ) : savedIngredients === null ? <p role="status">Loading household ingredients…</p> : (
        <>
          {saved.length > 0 && <div>
            <h3>In your household</h3>
            <div className="form-actions">{saved.map(item => (
              <button className="button secondary-button" type="button" key={item.id} onClick={() => onSaved(item)}>
                {item.name} ({ingredientUnitLabels[item.unit]})
              </button>
            ))}</div>
          </div>}
          {common.length > 0 && <div>
            <h3>Common ingredients</h3>
            <div className="form-actions">{common.map(item => (
              <button className="button secondary-button" type="button" key={item.name} onClick={() => onNew(item, false)}>{item.name}</button>
            ))}</div>
          </div>}
          {name && !saved.length && !common.length && <p className="field-hint">No matching ingredients.</p>}
          {name && !exactSaved && !exactCommon && (
            <button className="button secondary-button" type="button" onClick={() => onNew({ name, unit: 'GRAM' }, true)}>
              Add custom ingredient
            </button>
          )}
        </>
      )}
      <button className="text-button" type="button" onClick={onCancel}>Cancel</button>
    </form>
  );
}
