import { useEffect, useState } from 'react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { ingredientUnitLabels } from '../api/ingredients';
import type { CookingReceipt, CookingRequest, RecipeAvailability, RecipeDetails } from '../api/recipes';

interface Props {
  recipe: RecipeDetails;
  onReload: () => void;
  storageKey: string;
  people: string;
  onPeopleChange: (people: string) => void;
}

function readPending(storageKey: string): CookingRequest | null {
  try {
    const saved = sessionStorage.getItem(storageKey);
    if (!saved) return null;
    const request = JSON.parse(saved) as CookingRequest;
    if (Number.isInteger(request.people) && request.people > 0 && request.people <= 2147483647
      && Number.isSafeInteger(request.expectedRevision) && request.expectedRevision > 0
      && typeof request.requestKey === 'string' && /^[A-Za-z0-9_-]{1,100}$/.test(request.requestKey)) return request;
  } catch {
    // A new confirmation requires working session storage.
  }
  return null;
}

export function AvailabilityPreview({ recipe, onReload, storageKey, people, onPeopleChange }: Props) {
  const [pending, setPending] = useState<CookingRequest | null>(() => readPending(storageKey));
  const [receipt, setReceipt] = useState<CookingReceipt | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [confirmError, setConfirmError] = useState<string | null>(null);
  const [preview, setPreview] = useState<RecipeAvailability | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const headcount = Number(people);
  const valid = people.trim() !== '' && Number.isInteger(headcount) && headcount > 0 && headcount <= 2147483647;

  useEffect(() => {
    if (pending) onPeopleChange(String(pending.people));
  }, [pending, onPeopleChange]);

  useEffect(() => {
    setPreview(null);
    setError(null);
    if (!valid || pending || recipe.archived) {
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
  }, [recipe.id, recipe.revision, recipe.archived, headcount, valid, attempt, pending]);

  const current = valid && preview?.people === headcount ? preview : null;

  function clearPending() {
    try {
      sessionStorage.removeItem(storageKey);
      setPending(null);
      return true;
    } catch {
      setConfirmError('Could not clear the saved confirmation. Check your browser session storage and retry.');
      return false;
    }
  }

  async function confirm(request: CookingRequest) {
    if (confirming) return;
    setConfirmError(null);
    try {
      sessionStorage.setItem(storageKey, JSON.stringify(request));
    } catch {
      setConfirmError('Unable to save a retry key. Enable browser session storage before confirming.');
      return;
    }
    setPending(request);
    setConfirming(true);
    try {
      const result = await apiRequest<CookingReceipt>(`/api/recipes/${recipe.id}/cook`, { method: 'POST', json: request });
      if (!result) throw new Error('Cooking response was unavailable');
      setReceipt(result);
      // Retain the key until the receipt is acknowledged, including when navigating away mid-request.
    } catch (reason) {
      if (reason instanceof ApiError && [400, 409].includes(reason.status)) {
        if (clearPending()) {
          setConfirmError(describeApiError(reason));
          setAttempt(value => value + 1);
        }
      } else {
        setConfirmError(`${describeApiError(reason)} Retry this confirmation to recover its result.`);
      }
    } finally {
      setConfirming(false);
    }
  }

  if (receipt) return (
    <section className="settings-panel availability-panel">
      <h2>Cooking confirmed</h2>
      <p role="status" className="form-success">{receipt.title} for {receipt.people} {receipt.people === 1 ? 'person' : 'people'} saved.</p>
      <p className="field-hint">Cooking receipt #{receipt.id}. Stock remaining immediately after cooking.</p>
      <ul className="batch-list">{receipt.ingredients.map(line => (
        <li key={line.ingredientId}>
          <strong>{line.ingredientName}</strong>
          <dl className="batch-details">
            <div><dt>Consumed</dt><dd>{line.consumedQuantity} {ingredientUnitLabels[line.unit]}</dd></div>
            <div><dt>Usable remaining</dt><dd>{line.remainingUsableQuantity} {ingredientUnitLabels[line.unit]}</dd></div>
          </dl>
          <ul className="deduction-list">{line.batches.map(batch => (
            <li key={batch.batchId}>Batch #{batch.batchId} · {batch.consumedQuantity} {ingredientUnitLabels[line.unit]} consumed · {batch.remainingQuantity} {ingredientUnitLabels[line.unit]} remaining</li>
          ))}</ul>
        </li>
      ))}</ul>
      {confirmError && <p role="alert" className="form-error">{confirmError}</p>}
      <button className="button" onClick={() => {
        if (clearPending()) {
          setReceipt(null);
          setConfirmError(null);
          setAttempt(value => value + 1);
        }
      }}>{recipe.archived ? 'Close receipt' : 'Plan another meal'}</button>
    </section>
  );

  if (pending) return (
    <section className="settings-panel availability-panel">
      <h2>{confirming ? 'Confirming cooking' : 'Resume cooking confirmation'}</h2>
      <p>{pending.people} {pending.people === 1 ? 'person' : 'people'}</p>
      {confirming ? <p role="status">Saving the meal and updating stock…</p> : (
        <>
          <p className="field-hint">This confirmation has a saved request key. Retry to recover the result safely.</p>
          {confirmError && <p role="alert" className="form-error">{confirmError}</p>}
          <button type="button" className="button" onClick={() => confirm(pending)}>Retry confirmation</button>
        </>
      )}
    </section>
  );

  if (recipe.archived) return confirmError ? <p className="form-error" role="alert">{confirmError}</p> : null;

  return (
    <section className="settings-panel availability-panel">
      <div className="panel-heading">
        <h2>Cooking preview</h2>
        <button className="button secondary-button" type="button" disabled={!valid || loading}
          onClick={() => setAttempt(value => value + 1)}>Refresh stock</button>
      </div>
      {confirmError && <p role="alert" className="form-error">{confirmError}</p>}
      <div className="form">
        <label>Number of people
          <input type="number" required min="1" max="2147483647" step="1" inputMode="numeric"
            value={people} aria-invalid={!valid} aria-describedby={!valid ? 'people-error' : undefined}
            onChange={event => { onPeopleChange(event.target.value); setConfirmError(null); }} />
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
                <button type="button" className="button secondary-button" onClick={() => onPeopleChange(String(current.suggestedPeople))}>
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
            <button type="button" className="button" disabled={!current.readyToCook || confirming}
              onClick={() => confirm({ people: headcount, expectedRevision: current.recipeRevision, requestKey: crypto.randomUUID() })}>
              Confirm cooking
            </button>
          </>
        )}
    </section>
  );
}
