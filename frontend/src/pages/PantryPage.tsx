import { useEffect, useState, type FormEvent } from 'react';
import { apiRequest, describeApiError } from '../api/client';
import { ingredientUnitLabels, quantityPattern, quantityUnitLabels, type Ingredient, type QuantityUnit } from '../api/ingredients';
import { movementLabels, type StockBatch, type StockMovement, type StockPage, type StockSummary } from '../api/stock';
import { ReceiptForm } from '../components/ReceiptForm';
import { BatchEditForm } from '../components/BatchEditForm';
import { Pagination } from '../components/Pagination';
import { IngredientSearch } from '../components/IngredientSearch';
import { Plus, ShoppingBasket, Boxes, History, PackageOpen } from 'lucide-react';

export function PantryPage() {
  const [stock, setStock] = useState<StockPage<StockSummary> | null>(null);
  const [batches, setBatches] = useState<StockPage<StockBatch> | null>(null);
  const [history, setHistory] = useState<StockPage<StockMovement> | null>(null);
  const [stockPage, setStockPage] = useState(0);
  const [batchPage, setBatchPage] = useState(0);
  const [historyPage, setHistoryPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [adding, setAdding] = useState(false);
  const [receiving, setReceiving] = useState(false);
  const [receiptIngredientId, setReceiptIngredientId] = useState<number>();
  const [editing, setEditing] = useState<StockBatch | null>(null);
  const [newIngredient, setNewIngredient] = useState<{ name: string; custom: boolean } | null>(null);
  const [unit, setUnit] = useState<QuantityUnit>('GRAM');
  const [description, setDescription] = useState('');
  const [initialQuantity, setInitialQuantity] = useState('0');
  const [receivedOn, setReceivedOn] = useState('');
  const [expiresOn, setExpiresOn] = useState('');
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
      apiRequest<StockPage<StockMovement>>(`/api/stock/movements?page=${historyPage}`, { signal: controller.signal }),
    ])
      .then(([stockData, batchData, historyData]) => {
        if (controller.signal.aborted) return;
        setStock(stockData ?? null);
        setBatches(batchData ?? null);
        setHistory(historyData ?? null);
      })
      .catch(error => { if (!controller.signal.aborted) setLoadError(describeApiError(error)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt, stockPage, batchPage, historyPage]);

  async function register(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!newIngredient) return;
    setBusy(true);
    setFormError(null);
    setFeedback(null);
    try {
      const created = await apiRequest<Ingredient>('/api/ingredients', {
        method: 'POST', json: { name: newIngredient.name, unit: unit === 'KILOGRAM' ? 'GRAM' : unit,
          initialQuantity, quantityUnit: unit, receivedOn: receivedOn || stock?.businessDate || null, expiresOn: expiresOn || null,
          ...(newIngredient.custom && description.trim() ? { description: description.trim() } : {}) },
      });
      if (!created) throw new Error('No ingredient was returned.');
      setFeedback(`${created.name} registered.`);
      setNewIngredient(null);
      setAdding(false);
      setStockPage(0);
      setBatchPage(0);
      setHistoryPage(0);
      setAttempt(value => value + 1);
    } catch (error) {
      setFormError(describeApiError(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pantry-page">
      <div className="page-heading kitchen-banner pantry-banner">
        <span className="kitchen-art art-groceries" aria-hidden="true" />
        <h1>Pantry</h1>
        {!adding && !receiving && !editing && <div className="form-actions">
          <button className={`button${stock && stock.totalElements > 0 ? ' secondary-button' : ''}`} onClick={() => { setAdding(true); setFeedback(null); }}><Plus size={18} aria-hidden="true" />Add ingredient</button>
          {stock && stock.totalElements > 0 && <button className="button" onClick={() => { setReceiptIngredientId(undefined); setReceiving(true); setFeedback(null); }}><ShoppingBasket size={18} aria-hidden="true" />Add groceries</button>}
        </div>}
      </div>
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {adding && (
        <section className="settings-panel narrow-panel">
          <h2>{newIngredient ? `Register ${newIngredient.name}` : 'Add ingredient'}</h2>
          {formError && <p role="alert" className="form-error">{formError}</p>}
          {!newIngredient ? <IngredientSearch
            onSaved={ingredient => { setReceiptIngredientId(ingredient.id); setAdding(false); setReceiving(true); }}
            onNew={(ingredient, custom) => {
              setNewIngredient({ name: ingredient.name, custom });
              setUnit(ingredient.unit);
              setDescription('');
              setInitialQuantity('0');
              setReceivedOn('');
              setExpiresOn('');
            }}
            onCancel={() => setAdding(false)}
          /> : <form className="form" onSubmit={register}>
            {newIngredient.custom && <label>Description (optional)
              <input value={description} maxLength={180} onChange={event => setDescription(event.target.value)}
                placeholder="e.g. Dried sour berries used as seasoning" />
            </label>}
            <label>Unit
              <select value={unit} onChange={event => { setUnit(event.target.value as QuantityUnit); setInitialQuantity('0'); }}>
                <option value="GRAM">Grams (g)</option>
                <option value="KILOGRAM">Kilograms (kg)</option>
                <option value="MILLILITRE">Millilitres (ml)</option>
                <option value="PIECE">Pieces (pcs)</option>
              </select>
            </label>
            <label>Initial quantity ({quantityUnitLabels[unit]})
              <input type="text" inputMode={unit === 'PIECE' ? 'numeric' : 'decimal'} pattern={quantityPattern(unit)}
                value={initialQuantity} required onChange={event => setInitialQuantity(event.target.value)} />
            </label>
            <p className="field-hint">Enter zero if you do not have this ingredient yet.</p>
            <label>Received date
              <input type="date" value={receivedOn || stock?.businessDate || ''} onChange={event => setReceivedOn(event.target.value)} />
            </label>
            <label>Expiry date (optional)
              <input type="date" value={expiresOn} onChange={event => setExpiresOn(event.target.value)} />
            </label>
            <div className="form-actions">
              <button className="button" type="submit" disabled={busy}>{busy ? 'Registering…' : 'Register ingredient'}</button>
              <button className="text-button" type="button" disabled={busy} onClick={() => { setNewIngredient(null); setFormError(null); }}>Back to search</button>
            </div>
          </form>}
        </section>
      )}
      {receiving && stock && <ReceiptForm businessDate={stock.businessDate} initialIngredientId={receiptIngredientId} onCancel={() => setReceiving(false)} onReceived={batch => {
        setFeedback(`${batch.ingredientName}: ${batch.remainingQty} ${ingredientUnitLabels[batch.unit]} received.`);
        setReceiving(false);
        setBatchPage(0);
        setHistoryPage(0);
        setAttempt(value => value + 1);
      }} />}
      <section className="settings-panel catalog-panel" aria-labelledby="catalog-heading">
        <h2 id="catalog-heading"><PackageOpen aria-hidden="true" />Ingredients</h2>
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
          <Pagination page={stock.page} totalPages={stock.totalPages} onPageChange={setStockPage} label="Ingredient pages" disabled={adding || receiving || Boolean(editing)} />
          </>
        )}
      </section>
      {!loading && !loadError && <section className="settings-panel" aria-labelledby="batches-heading">
        <h2 id="batches-heading"><Boxes aria-hidden="true" />Grocery batches</h2>
        {!batches || batches.items.length === 0 ? <p className="field-hint">No grocery purchases recorded yet.</p> : (
          <>
            <ul className="batch-list">{batches.items.map(batch => (
              <li key={batch.id}>
                <div className="batch-heading">
                  <div className="batch-identity"><strong>{batch.ingredientName}</strong><small>Batch #{batch.id}</small></div>
                  <strong>{batch.remainingQty} {ingredientUnitLabels[batch.unit]}</strong>
                </div>
                <dl className="batch-details">
                  <div><dt>Received</dt><dd>{batch.receivedOn}</dd></div>
                  <div><dt>Expiry</dt><dd>{batch.expiresOn || 'Undated'}</dd></div>
                  <div><dt>Status</dt><dd>{batch.remainingQty === '0' ? 'Depleted' : batch.expired ? 'Expired' : 'Usable'}</dd></div>
                </dl>
                {editing?.id === batch.id ? <BatchEditForm key={batch.id} batch={editing} onCancel={() => setEditing(null)} onUpdated={(_, message) => {
                  setEditing(null);
                  setFeedback(message);
                  setHistoryPage(0);
                  setAttempt(value => value + 1);
                }} /> : <button className="text-button" disabled={adding || receiving || Boolean(editing)}
                  onClick={() => { setEditing(batch); setFeedback(null); }} aria-label={`Manage batch ${batch.id} (${batch.ingredientName})`}>Manage batch</button>}
              </li>
            ))}</ul>
            <Pagination page={batches.page} totalPages={batches.totalPages} onPageChange={setBatchPage} label="Grocery batch pages" disabled={adding || receiving || Boolean(editing)} />
          </>
        )}
      </section>}
      {!loading && !loadError && <section className="settings-panel" aria-labelledby="history-heading">
        <h2 id="history-heading"><History aria-hidden="true" />Stock movement history</h2>
        {!history || history.items.length === 0 ? <p className="field-hint">No stock movements yet.</p> : (
          <>
            <ul className="batch-list">{history.items.map(movement => (
              <li key={movement.id}>
                <div className="batch-heading">
                  <div className="batch-identity"><strong>{movementLabels[movement.kind]} · {movement.ingredientName}</strong><small>Batch #{movement.batchId}</small></div>
                  <strong>{movement.deltaQty !== '0' && !movement.deltaQty.startsWith('-') ? '+' : ''}{movement.deltaQty} {ingredientUnitLabels[movement.unit]}</strong>
                </div>
                <p className="movement-reason">{movement.reason}</p>
                {movement.dateChange && <dl className="batch-details">
                  <div><dt>Received date</dt><dd>{movement.dateChange.receivedBefore} → {movement.dateChange.receivedAfter}</dd></div>
                  <div><dt>Expiry date</dt><dd>{movement.dateChange.expiryBefore || 'Undated'} → {movement.dateChange.expiryAfter || 'Undated'}</dd></div>
                </dl>}
                <p className="movement-meta">{movement.actorEmail} · <time dateTime={movement.createdAt}>{new Date(movement.createdAt).toLocaleString()}</time></p>
              </li>
            ))}</ul>
            <Pagination page={history.page} totalPages={history.totalPages} onPageChange={setHistoryPage} label="Stock movement pages" disabled={adding || receiving || Boolean(editing)} />
          </>
        )}
      </section>}
    </div>
  );
}
