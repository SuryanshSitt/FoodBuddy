import { useEffect, useState } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels } from '../api/ingredients';
import type { RecipeAvailability, RecipeDetails } from '../api/recipes';

interface Props {
  recipe: RecipeDetails;
  onReload: () => void;
}

export function AvailabilityPreview({ recipe, onReload }: Props) {
  const [people, setPeople] = useState(String(recipe.baseServings));
  const [preview, setPreview] = useState<RecipeAvailability | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const headcount = Number(people);
  const valid = people.trim() !== '' && Number.isInteger(headcount) && headcount > 0 && headcount <= 2147483647;

  useEffect(() => {
    setPreview(null);
    setError(null);
    if (!valid) {
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    apiRequest<RecipeAvailability>(`/api/recipes/${recipe.id}/availability?people=${headcount}`, { signal: controller.signal })
      .then(value => {
        if (!controller.signal.aborted) {
          if (!value) throw new Error('Availability unavailable');
          setPreview(value);
        }
      })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [recipe.id, recipe.revision, headcount, valid, attempt]);

  const current = valid && preview?.people === headcount ? preview : null;

  return (
    <section className="settings-panel availability-panel">
      <div className="panel-heading">
        <h2>Cooking preview</h2>
        <button className="button secondary-button" type="button" disabled={!valid || loading}
          onClick={() => setAttempt(value => value + 1)}>Refresh stock</button>
      </div>
      <div className="form">
        <label>Number of people
          <input type="number" required min="1" max="2147483647" step="1" inputMode="numeric"
            value={people} aria-invalid={!valid} aria-describedby={!valid ? 'people-error' : undefined}
            onChange={event => setPeople(event.target.value)} />
        </label>
      </div>
      {!valid ? <p id="people-error" role="alert" className="form-error">Enter a positive whole number of people.</p>
        : loading ? <p role="status">Checking stock…</p>
        : error ? <p role="alert" className="form-error">{error}</p>
        : current && current.recipeRevision !== recipe.revision ? (
          <><p role="alert" className="form-error">This recipe changed. Reload it to review the latest quantities.</p>
            <button className="button secondary-button" onClick={onReload}>Reload latest recipe</button></>
        ) : current && (
          <>
            <p role="status" className={current.readyToCook ? 'form-success' : 'form-error'}>
              {current.readyToCook ? 'All ingredients are available.' : 'Cooking is blocked by shortages or fractional pieces.'}
            </p>
            <p className="field-hint">Usable stock as of {current.asOfDate}.</p>
            <table className="catalog-table availability-table">
              <thead><tr><th scope="col">Ingredient</th><th scope="col">Required</th><th scope="col">Usable</th><th scope="col">Shortage</th></tr></thead>
              <tbody>{current.ingredients.map(line => (
                <tr key={line.ingredientId}>
                  <th scope="row">{line.ingredientName}{!line.compatible && <small className="piece-warning">Whole pieces required</small>}</th>
                  <td>{line.requiredQuantity} {ingredientUnitLabels[line.unit]}</td>
                  <td>{line.usableQuantity} {ingredientUnitLabels[line.unit]}</td>
                  <td className={line.missingQuantity !== '0' ? 'shortage-quantity' : undefined}>{line.missingQuantity} {ingredientUnitLabels[line.unit]}</td>
                </tr>
              ))}</tbody>
            </table>
            {current.suggestedPeople !== null && (
              <div className="form-actions">
                <p>Choose a headcount that uses whole pieces for every ingredient.</p>
                <button type="button" className="button secondary-button" onClick={() => setPeople(String(current.suggestedPeople))}>
                  Use {current.suggestedPeople} {current.suggestedPeople === 1 ? 'person' : 'people'}
                </button>
              </div>
            )}
            <h3>Proposed batch deductions</h3>
            <ul className="batch-list">{current.ingredients.map(line => (
              <li key={line.ingredientId}>
                <strong>{line.ingredientName}</strong>
                {!line.compatible ? <p className="field-hint">Choose a compatible headcount to allocate whole pieces.</p>
                  : line.deductions.length === 0 ? <p className="field-hint">No usable batches.</p>
                  : <ul className="deduction-list">{line.deductions.map(batch => (
                    <li key={batch.batchId}>Batch #{batch.batchId} · {batch.expiresOn ? `Expires ${batch.expiresOn}` : 'Undated'} · {batch.quantity} {ingredientUnitLabels[line.unit]}</li>
                  ))}</ul>}
              </li>
            ))}</ul>
            <p className="field-hint">Preview only. Stock balances are unchanged.</p>
          </>
        )}
    </section>
  );
}
