import { useState, type FormEvent } from 'react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { ingredientUnitLabels } from '../api/ingredients';
import type { StockBatch } from '../api/stock';

type EditMode = 'correction' | 'discard' | 'dates';

interface Props {
  batch: StockBatch;
  onUpdated: (batch: StockBatch, message: string) => void;
  onCancel: () => void;
}

export function BatchEditForm({ batch, onUpdated, onCancel }: Props) {
  const [current, setCurrent] = useState(batch);
  const [mode, setMode] = useState<EditMode>('correction');
  const [quantity, setQuantity] = useState(batch.remainingQty);
  const [receivedOn, setReceivedOn] = useState(batch.receivedOn);
  const [expiresOn, setExpiresOn] = useState(batch.expiresOn ?? '');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [stale, setStale] = useState(false);
  const unit = ingredientUnitLabels[current.unit];
  const pieces = current.unit === 'PIECE';
  const base = `/api/stock/batches/${batch.id}`;

  function chooseMode(value: EditMode) {
    setMode(value);
    setQuantity(current.remainingQty);
    setReceivedOn(current.receivedOn);
    setExpiresOn(current.expiresOn ?? '');
    setError(null);
    setStale(false);
  }

  async function refresh() {
    setBusy(true);
    setError(null);
    try {
      const updated = await apiRequest<StockBatch>(base);
      if (!updated) throw new Error('Batch was not returned.');
      setCurrent(updated);
      setStale(false);
    } catch (cause) {
      setError(describeApiError(cause));
    } finally {
      setBusy(false);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      let updated: StockBatch | undefined;
      if (mode === 'correction') {
        updated = await apiRequest<StockBatch>(`${base}/corrections`, {
          method: 'POST', json: { balance: quantity, expectedBalance: current.remainingQty, reason: reason.trim() },
        });
      } else if (mode === 'discard') {
        updated = await apiRequest<StockBatch>(`${base}/discards`, {
          method: 'POST', json: { quantity, reason: reason.trim() },
        });
      } else {
        updated = await apiRequest<StockBatch>(`${base}/dates`, {
          method: 'PATCH', json: { receivedOn, expiresOn: expiresOn || null, expectedReceivedOn: current.receivedOn,
            expectedExpiresOn: current.expiresOn, reason: reason.trim() },
        });
      }
      if (!updated) throw new Error('No batch was returned.');
      onUpdated(updated, mode === 'correction' ? 'Balance corrected.' : mode === 'discard' ? 'Stock discarded.' : 'Batch dates updated.');
    } catch (cause) {
      setError(describeApiError(cause));
      setStale(cause instanceof ApiError && cause.status === 409);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="batch-edit-form" aria-label={`Manage batch ${batch.id}`}>
      <p className="field-hint">Current balance: {current.remainingQty} {unit}</p>
      <form className="form" onSubmit={submit}>
        {error && <p role="alert" className="form-error">{error}</p>}
        {stale && <button type="button" className="button secondary-button" onClick={refresh} disabled={busy}>Refresh batch</button>}
        <label>Stock change
          <select value={mode} onChange={event => chooseMode(event.target.value as EditMode)} disabled={busy}>
            <option value="correction">Correct balance</option>
            <option value="discard" disabled={current.remainingQty === '0'}>Discard stock</option>
            <option value="dates">Edit dates</option>
          </select>
        </label>
        {mode === 'dates' ? (
          <>
            <label>Received date<input type="date" required value={receivedOn} onChange={event => setReceivedOn(event.target.value)} /></label>
            <label>Expiry date (optional)<input type="date" value={expiresOn} onChange={event => setExpiresOn(event.target.value)} /></label>
          </>
        ) : (
          <label>{mode === 'correction' ? 'Corrected balance' : 'Discard quantity'} ({unit})
            <input type="number" inputMode={pieces ? 'numeric' : 'decimal'} value={quantity} required
              min={mode === 'correction' ? '0' : pieces ? '1' : '0.001'} max={mode === 'discard' ? current.remainingQty : undefined}
              step={pieces ? '1' : '0.001'} onChange={event => setQuantity(event.target.value)} />
          </label>
        )}
        <label>Reason
          <textarea rows={2} maxLength={255} required value={reason} onChange={event => setReason(event.target.value)} />
        </label>
        <div className="form-actions">
          <button className="button" type="submit" disabled={busy || stale}>{busy ? 'Saving…' : 'Save change'}</button>
          <button className="text-button" type="button" disabled={busy} onClick={onCancel}>Cancel</button>
        </div>
      </form>
    </section>
  );
}
