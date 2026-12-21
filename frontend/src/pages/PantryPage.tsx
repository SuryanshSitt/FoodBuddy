import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels, type Ingredient, type IngredientUnit } from '../api/ingredients';
import type { StockBatch, StockPage, StockSummary } from '../api/stock';
import { ReceiptForm } from '../components/ReceiptForm';

function Pagination({ page, totalPages, onPageChange, label }: {
  page: number; totalPages: number; onPageChange: (page: number) => void; label: string;
}) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pagination" aria-label={label}>
      <button className="button secondary-button" disabled={page === 0} onClick={() => onPageChange(page - 1)}>Previous</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button className="button secondary-button" disabled={page + 1 >= totalPages} onClick={() => onPageChange(page + 1)}>Next</button>
    </nav>
  );
}

export function PantryPage() {
  const [stock, setStock] = useState<StockPage<StockSummary> | null>(null);
  const [batches, setBatches] = useState<StockPage<StockBatch> | null>(null);
  const [stockPage, setStockPage] = useState(0);
  const [batchPage, setBatchPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [adding, setAdding] = useState(false);
  const [receiving, setReceiving] = useState(false);
  const [name, setName] = useState('');
  const [unit, setUnit] = useState<IngredientUnit>('GRAM');
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  useEffect(() => { document.title = 'Pantry | FoodBuddy'; }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    Promise.all([
      apiRequest<StockPage<StockSummary>>(`/api/stock?page=${stockPage}`, { signal: controller.signal }),
      apiRequest<StockPage<StockBatch>>(`/api/stock/batches?page=${batchPage}`, { signal: controller.signal }),
    ])
      .then(([stockData, batchData]) => {
        if (controller.signal.aborted) return;
        setStock(stockData ?? null);
        setBatches(batchData ?? null);
      })
      .catch(error => { if (!controller.signal.aborted) setLoadError(describeApiError(error)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt, stockPage, batchPage]);

  async function register(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setFormError(null);
    setFeedback(null);
    try {
      const created = await apiRequest<Ingredient>('/api/ingredients', {
        method: 'POST', json: { name: name.trim(), unit },
      });
      if (!created) throw new Error('No ingredient was returned.');
      setFeedback(`${created.name} registered.`);
      setName('');
      setUnit('GRAM');
      setAdding(false);
      setAttempt(value => value + 1);
    } catch (error) {
      setFormError(describeApiError(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pantry-page">
      <div className="page-heading">
        <h1>Pantry</h1>
        {!adding && !receiving && <div className="form-actions">
          <button className={`button${stock && stock.totalElements > 0 ? ' secondary-button' : ''}`} onClick={() => { setAdding(true); setFeedback(null); }}>Add ingredient</button>
          {stock && stock.totalElements > 0 && <button className="button" onClick={() => { setReceiving(true); setFeedback(null); }}>Add groceries</button>}
        </div>}
      </div>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {adding && (
        <section className="settings-panel narrow-panel">
          <h2>Register ingredient</h2>
          {formError && <p role="alert" className="form-error">{formError}</p>}
          <form className="form" onSubmit={register}>
            <label>Ingredient name
              <input value={name} maxLength={100} required onChange={event => setName(event.target.value)} />
            </label>
            <label>Unit
              <select value={unit} onChange={event => setUnit(event.target.value as IngredientUnit)}>
                <option value="GRAM">Grams (g)</option>
                <option value="MILLILITRE">Millilitres (ml)</option>
                <option value="PIECE">Pieces (pcs)</option>
              </select>
            </label>
            <div className="form-actions">
              <button className="button" type="submit" disabled={busy}>{busy ? 'Registering…' : 'Register ingredient'}</button>
              <button className="text-button" type="button" disabled={busy} onClick={() => { setAdding(false); setFormError(null); }}>Cancel</button>
            </div>
          </form>
        </section>
      )}
      {receiving && stock && <ReceiptForm businessDate={stock.businessDate} onCancel={() => setReceiving(false)} onReceived={batch => {
        setFeedback(`${batch.ingredientName}: ${batch.remainingQty} ${ingredientUnitLabels[batch.unit]} received.`);
        setReceiving(false);
        setBatchPage(0);
        setAttempt(value => value + 1);
      }} />}
      <section className="settings-panel catalog-panel" aria-labelledby="catalog-heading">
        <h2 id="catalog-heading">Ingredients</h2>
        {loading ? <p role="status">Loading pantry…</p> : loadError ? (
          <>
            <p className="form-error" role="alert">{loadError}</p>
            <button className="button secondary-button" onClick={() => setAttempt(value => value + 1)}>Try again</button>
          </>
        ) : !stock || stock.items.length === 0 ? <p className="field-hint">No ingredients yet. Add an ingredient to get started.</p> : (
          <>
          <table className="catalog-table">
            <thead><tr><th scope="col">Ingredient</th><th scope="col">Usable</th><th scope="col">Total</th></tr></thead>
            <tbody>{stock.items.map(ingredient => (
              <tr key={ingredient.ingredientId}>
                <td>{ingredient.ingredientName}</td>
                <td>{ingredient.usableQty} {ingredientUnitLabels[ingredient.unit]}</td>
                <td>{ingredient.totalQty} {ingredientUnitLabels[ingredient.unit]}</td>
              </tr>
            ))}</tbody>
          </table>
          <Pagination page={stock.page} totalPages={stock.totalPages} onPageChange={setStockPage} label="Ingredient pages" />
          </>
        )}
      </section>
      {!loading && !loadError && <section className="settings-panel" aria-labelledby="batches-heading">
        <h2 id="batches-heading">Grocery batches</h2>
        {!batches || batches.items.length === 0 ? <p className="field-hint">No grocery purchases recorded yet.</p> : (
          <>
            <ul className="batch-list">{batches.items.map(batch => (
              <li key={batch.id}>
                <div className="batch-heading"><strong>{batch.ingredientName}</strong><strong>{batch.remainingQty} {ingredientUnitLabels[batch.unit]}</strong></div>
                <dl className="batch-details">
                  <div><dt>Received</dt><dd>{batch.receivedOn}</dd></div>
                  <div><dt>Expiry</dt><dd>{batch.expiresOn || 'Undated'}</dd></div>
                  <div><dt>Status</dt><dd>{batch.expired ? 'Expired' : batch.remainingQty === '0' ? 'Depleted' : 'Usable'}</dd></div>
                </dl>
              </li>
            ))}</ul>
            <Pagination page={batches.page} totalPages={batches.totalPages} onPageChange={setBatchPage} label="Grocery batch pages" />
          </>
        )}
      </section>}
    </div>
  );
}
