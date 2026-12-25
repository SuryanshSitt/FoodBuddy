import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels, quantityPattern, quantityUnitLabels, type Ingredient, type QuantityUnit } from '../api/ingredients';
import type { StockBatch } from '../api/stock';

interface ReceiptFormProps {
  businessDate: string;
  initialIngredientId?: number;
  onReceived: (batch: StockBatch) => void;
  onCancel: () => void;
}

export function ReceiptForm({ businessDate, initialIngredientId, onReceived, onCancel }: ReceiptFormProps) {
  const [ingredients, setIngredients] = useState<Ingredient[]>([]);
  const [ingredientId, setIngredientId] = useState(String(initialIngredientId ?? ''));
  const [quantity, setQuantity] = useState('');
  const [kilograms, setKilograms] = useState(false);
  const [receivedOn, setReceivedOn] = useState(businessDate);
  const [expiresOn, setExpiresOn] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    apiRequest<Ingredient[]>('/api/ingredients', { signal: controller.signal })
      .then(value => {
        if (controller.signal.aborted) return;
        setIngredients(value ?? []);
        setIngredientId(current => {
          if (value?.some(item => String(item.id) === current)) return current;
          return initialIngredientId === undefined ? String(value?.[0]?.id ?? '') : '';
        });
      })
      .catch(reason => { if (!controller.signal.aborted) setLoadError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt, initialIngredientId]);

  const ingredient = ingredients.find(item => String(item.id) === ingredientId);
  const pieces = ingredient?.unit === 'PIECE';
  const inputUnit: QuantityUnit = ingredient?.unit === 'GRAM' && kilograms ? 'KILOGRAM' : ingredient?.unit ?? 'GRAM';

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      const batch = await apiRequest<StockBatch>('/api/stock/batches', {
        method: 'POST',
        json: { ingredientId: Number(ingredientId), quantity, receivedOn, expiresOn: expiresOn || null,
          ...(inputUnit === 'KILOGRAM' ? { quantityUnit: inputUnit } : {}) },
      });
      if (!batch) throw new Error('No stock batch was returned.');
      onReceived(batch);
    } catch (reason) {
      setError(describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="settings-panel narrow-panel">
      <h2>Receive groceries</h2>
      {loading ? <p role="status">Loading ingredients…</p> : loadError ? (
        <><p role="alert" className="form-error">{loadError}</p><button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button></>
      ) : ingredients.length === 0 ? <p className="field-hint">Register an ingredient before receiving groceries.</p> : (
        <form className="form" onSubmit={submit}>
          {error && <p role="alert" className="form-error">{error}</p>}
          <label>Ingredient
            <select value={ingredientId} required onChange={event => { setIngredientId(event.target.value); setKilograms(false); setQuantity(''); }}>
              {!ingredient && <option value="">Choose an ingredient</option>}
              {ingredients.map(item => <option key={item.id} value={item.id}>{item.name} ({ingredientUnitLabels[item.unit]})</option>)}
            </select>
          </label>
          {ingredient?.unit === 'GRAM' && <label>Quantity unit
            <select value={inputUnit} onChange={event => { setKilograms(event.target.value === 'KILOGRAM'); setQuantity(''); }}>
              <option value="GRAM">Grams (g)</option><option value="KILOGRAM">Kilograms (kg)</option>
            </select>
          </label>}
          <label>Quantity{ingredient ? ` (${quantityUnitLabels[inputUnit]})` : ''}
            <input type="text" inputMode={pieces ? 'numeric' : 'decimal'} pattern={quantityPattern(inputUnit)}
              value={quantity} required onChange={event => setQuantity(event.target.value)} />
          </label>
          <label>Received date
            <input type="date" value={receivedOn} required onChange={event => setReceivedOn(event.target.value)} />
          </label>
          <label>Expiry date (optional)
            <input type="date" value={expiresOn} onChange={event => setExpiresOn(event.target.value)} />
          </label>
          <button className="button" type="submit" disabled={busy || !ingredient}>{busy ? 'Saving…' : 'Save receipt'}</button>
        </form>
      )}
      <button className="text-button" type="button" disabled={busy} onClick={onCancel}>Cancel</button>
    </section>
  );
}
