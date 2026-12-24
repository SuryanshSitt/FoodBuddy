import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PantryPage } from './PantryPage';
import type { StockBatch, StockMovement, StockSummary } from '../api/stock';

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
}

function page<T>(items: T[]) {
  return { items, page: 0, totalPages: items.length ? 1 : 0, totalElements: items.length, businessDate: '2026-12-21' };
}

afterEach(() => vi.unstubAllGlobals());

describe('ingredient catalog', () => {
  it('registers kilograms and initial quantity in one request without a spinner', async () => {
    const catalog: StockSummary[] = [];
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/ingredients' && options.method !== 'POST') return json([]);
      if (path === '/api/ingredients' && options.method === 'POST') {
        const request = JSON.parse(options.body as string);
        expect(request).toMatchObject({ unit: 'GRAM', quantityUnit: 'KILOGRAM', initialQuantity: '0.5', expiresOn: '2026-12-30' });
        catalog.push({ ingredientId: 1, ingredientName: request.name, unit: 'GRAM', totalQty: '500', usableQty: '500' });
        return json({ id: 1, name: request.name, unit: 'GRAM' }, 201);
      }
      return json(page(path.startsWith('/api/stock/batches') || path.startsWith('/api/stock/movements') ? [] : catalog));
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);
    await screen.findByText('No ingredients yet. Add an ingredient to get started.');
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Search ingredients'), { target: { value: 'chawal' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Rice' }));
    fireEvent.change(screen.getByLabelText('Unit'), { target: { value: 'KILOGRAM' } });
    const quantity = screen.getByLabelText('Initial quantity (kg)');
    expect(quantity).toHaveAttribute('type', 'text');
    fireEvent.change(quantity, { target: { value: '0.5' } });
    fireEvent.wheel(quantity, { deltaY: 100 });
    expect(quantity).toHaveValue('0.5');
    fireEvent.change(screen.getByLabelText('Expiry date (optional)'), { target: { value: '2026-12-30' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));
    expect(await screen.findByText('Rice registered.')).toBeInTheDocument();
    expect(await screen.findAllByRole('cell', { name: '500 g' })).toHaveLength(2);
  });

  it('registers rice and displays its base unit', async () => {
    const catalog: StockSummary[] = [];
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/ingredients' && options.method !== 'POST') return json([]);
      if (options.method === 'POST') {
        const request = JSON.parse(options.body as string);
        const created = { id: 1, ...request };
        catalog.push({ ingredientId: created.id, ingredientName: created.name, unit: created.unit, totalQty: '0', usableQty: '0' });
        return json(created, 201);
      }
      return json(page(path.startsWith('/api/stock/batches') || path.startsWith('/api/stock/movements') ? [] : catalog));
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);

    expect(await screen.findByText('No ingredients yet. Add an ingredient to get started.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Search ingredients'), { target: { value: 'Rice' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Rice' }));
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));

    expect(await screen.findByText('Rice registered.')).toBeInTheDocument();
    expect(await screen.findByRole('cell', { name: 'Rice' })).toBeInTheDocument();
    expect(screen.getAllByRole('cell', { name: '0 g' })).toHaveLength(2);
  });

  it('preserves the submitted form after a duplicate ingredient error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (options.method === 'POST') return json({ detail: 'Ingredient already exists.', requestId: 'request-123' }, 409);
      if (path === '/api/ingredients') return json([]);
      return json(page(path.startsWith('/api/stock/batches') || path.startsWith('/api/stock/movements') ? [] : [{ ingredientId: 1, ingredientName: 'Eggs', unit: 'PIECE', usableQty: '0', totalQty: '0' }]));
    }));
    render(<PantryPage />);

    expect(await screen.findByRole('cell', { name: 'Eggs' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Search ingredients'), { target: { value: 'Eggs' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Eggs' }));
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ingredient already exists. (Request ID: request-123)');
    expect(screen.getByRole('heading', { name: 'Register Eggs' })).toBeInTheDocument();
    expect(screen.getByLabelText('Unit')).toHaveValue('PIECE');
  });

  it('offers a saved ingredient for a typo and preselects it in the receipt form', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/ingredients') return json([
        { id: 1, name: 'Rice', unit: 'GRAM' },
        { id: 2, name: 'Tomatoes', unit: 'GRAM' },
      ]);
      return json(page([]));
    }));
    render(<PantryPage />);
    await screen.findByText('No ingredients yet. Add an ingredient to get started.');
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Search ingredients'), { target: { value: 'tomatos' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Tomatoes (g)' }));

    expect(await screen.findByLabelText('Ingredient')).toHaveValue('2');
    expect(screen.getByLabelText('Quantity (g)')).toBeInTheDocument();
  });

  it('lets the user register an uncommon ingredient with an optional description', async () => {
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/ingredients') {
        if (options.method !== 'POST') return json([]);
        return json({ id: 1, name: 'Kokum', unit: 'GRAM' }, 201);
      }
      return json(page([]));
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);
    await screen.findByText('No ingredients yet. Add an ingredient to get started.');
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Search ingredients'), { target: { value: 'Kokum' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Add custom ingredient' }));
    fireEvent.change(screen.getByLabelText('Description (optional)'), { target: { value: 'Dried sour fruit' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));

    expect(await screen.findByText('Kokum registered.')).toBeInTheDocument();
    const request = fetchMock.mock.calls.find(([path, options]) => path === '/api/ingredients' && options.method === 'POST');
    expect(JSON.parse(request?.[1].body as string)).toMatchObject({ name: 'Kokum', description: 'Dried sour fruit' });
  });

  it('offers a retry when loading the catalog fails', async () => {
    let failed = false;
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
      if (path.startsWith('/api/stock/batches') || path.startsWith('/api/stock/movements')) return json(page([]));
      if (!failed) { failed = true; return json({ detail: 'Could not load ingredients.' }, 500); }
      return json(page([{ ingredientId: 2, ingredientName: 'Milk', unit: 'MILLILITRE', usableQty: '0', totalQty: '0' }]));
    }));
    render(<PantryPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load ingredients.');
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('cell', { name: 'Milk' })).toBeInTheDocument();
    expect(screen.getAllByRole('cell', { name: '0 ml' })).toHaveLength(2);
  });

  it('receives a grocery batch and refreshes its usable and total quantities', async () => {
    const batches: StockBatch[] = [];
    const summary: StockSummary = { ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', totalQty: '0', usableQty: '0' };
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/ingredients') return json([{ id: 1, name: 'Rice', unit: 'GRAM' }]);
      if (path === '/api/stock/batches' && options.method === 'POST') {
        const request = JSON.parse(options.body as string);
        const batch: StockBatch = { id: 1, ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', remainingQty: request.quantity,
          receivedOn: request.receivedOn, expiresOn: request.expiresOn, expired: false };
        batches.push(batch);
        summary.totalQty = request.quantity;
        summary.usableQty = request.quantity;
        return json(batch, 201);
      }
      if (path.startsWith('/api/stock/batches')) return json(page(batches));
      if (path.startsWith('/api/stock/movements')) return json(page([]));
      return json(page([summary]));
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);

    expect(await screen.findByRole('cell', { name: 'Rice' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add groceries' }));
    fireEvent.change(await screen.findByLabelText('Quantity (g)'), { target: { value: '150' } });
    expect(screen.getByLabelText('Received date')).toHaveValue('2026-12-21');
    fireEvent.click(screen.getByRole('button', { name: 'Save receipt' }));

    expect(await screen.findByText('Rice: 150 g received.')).toBeInTheDocument();
    expect(await screen.findAllByRole('cell', { name: '150 g' })).toHaveLength(2);
    expect(await screen.findByText('Undated')).toBeInTheDocument();
    expect(screen.getByText('Usable', { selector: 'dd' })).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith('/api/stock/batches', expect.objectContaining({ method: 'POST',
      body: JSON.stringify({ ingredientId: 1, quantity: '150', receivedOn: '2026-12-21', expiresOn: null }) }));
  });

  it('shows separate expired and undated batches and the usable total', async () => {
    const batch = (id: number, remainingQty: string, expiresOn: string | null, expired: boolean): StockBatch => ({
      id, ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', remainingQty, receivedOn: '2026-12-20', expiresOn, expired,
    });
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
      if (path.startsWith('/api/stock/batches')) return json(page([batch(1, '150', '2026-12-20', true), batch(2, '500', '2026-12-28', false), batch(3, '50', null, false)]));
      if (path.startsWith('/api/stock/movements')) return json(page([]));
      return json(page([{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', usableQty: '550', totalQty: '700' }]));
    }));
    render(<PantryPage />);

    expect(await screen.findByRole('cell', { name: '550 g' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: '700 g' })).toBeInTheDocument();
    expect(screen.getByText('Expired')).toBeInTheDocument();
    expect(screen.getByText('Undated')).toBeInTheDocument();
  });

  it('corrects a batch and refreshes its balance and movement history', async () => {
    const batch: StockBatch = { id: 1, ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', remainingQty: '150', receivedOn: '2026-12-21', expiresOn: null, expired: false };
    const movements: StockMovement[] = [];
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/stock/batches/1/corrections') {
        const request = JSON.parse(options.body as string);
        batch.remainingQty = request.balance;
        movements.push({ id: 2, batchId: 1, ingredientName: 'Rice', unit: 'GRAM', kind: 'CORRECTION', deltaQty: '-30',
          reason: request.reason, actorEmail: 'owner@example.com', createdAt: '2026-12-21T10:00:00Z', dateChange: null });
        return json(batch);
      }
      if (path.startsWith('/api/stock/batches')) return json(page([batch]));
      if (path.startsWith('/api/stock/movements')) return json(page(movements));
      return json(page([{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', totalQty: batch.remainingQty, usableQty: batch.remainingQty }]));
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);
    fireEvent.click(await screen.findByRole('button', { name: 'Manage batch 1 (Rice)' }));
    fireEvent.change(screen.getByLabelText('Corrected balance (g)'), { target: { value: '120' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Counted again' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save change' }));
    expect(await screen.findByText('Balance corrected.')).toBeInTheDocument();
    expect(await screen.findAllByRole('cell', { name: '120 g' })).toHaveLength(2);
    expect(await screen.findByText('Correction · Rice')).toBeInTheDocument();
    expect(screen.getByText('-30 g')).toBeInTheDocument();
    expect(screen.getByText('Counted again')).toBeInTheDocument();
  });
});
