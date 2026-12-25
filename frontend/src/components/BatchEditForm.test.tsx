import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { BatchEditForm } from './BatchEditForm';
import type { StockBatch } from '../api/stock';

const batch: StockBatch = { id: 1, ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', remainingQty: '150',
  receivedOn: '2026-12-21', expiresOn: null, expired: false };

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status });
}

afterEach(() => vi.unstubAllGlobals());

describe('batch changes', () => {
  it('preserves the correction after a stale balance and refreshes the expected balance', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ detail: 'Stock balance changed.' }, 409))
      .mockResolvedValueOnce(json({ ...batch, remainingQty: '140' }))
      .mockResolvedValueOnce(json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ ...batch, remainingQty: '120' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUpdated = vi.fn();
    render(<BatchEditForm batch={batch} onUpdated={onUpdated} onCancel={vi.fn()} />);

    fireEvent.change(screen.getByLabelText('Corrected balance (g)'), { target: { value: '120' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Recount' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save change' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Stock balance changed.');
    expect(screen.getByLabelText('Corrected balance (g)')).toHaveValue('120');
    expect(screen.getByLabelText('Reason')).toHaveValue('Recount');
    expect(screen.getByRole('button', { name: 'Save change' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Refresh batch' }));
    expect(await screen.findByText('Current balance: 140 g')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Save change' }));
    await vi.waitFor(() => expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({ remainingQty: '120' }), 'Balance corrected.'));
    expect(fetchMock).toHaveBeenCalledWith('/api/stock/batches/1/corrections', expect.objectContaining({
      body: JSON.stringify({ balance: '120', expectedBalance: '140', reason: 'Recount' }),
    }));
  });

  it('defaults discard to the full remaining balance and allows partial discard', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ ...batch, remainingQty: '130' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUpdated = vi.fn();
    render(<BatchEditForm batch={batch} onUpdated={onUpdated} onCancel={vi.fn()} />);
    fireEvent.change(screen.getByLabelText('Stock change'), { target: { value: 'discard' } });
    expect(screen.getByLabelText('Discard quantity (g)')).toHaveValue('150');
    fireEvent.change(screen.getByLabelText('Discard quantity (g)'), { target: { value: '20' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Spilled' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save change' }));
    await vi.waitFor(() => expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({ remainingQty: '130' }), 'Stock discarded.'));
    expect(fetchMock).toHaveBeenCalledWith('/api/stock/batches/1/discards', expect.objectContaining({ body: JSON.stringify({ quantity: '20', reason: 'Spilled' }) }));
  });

  it('submits date edits with the original dates and reason', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' }))
      .mockResolvedValueOnce(json({ ...batch, expiresOn: '2026-12-25' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUpdated = vi.fn();
    render(<BatchEditForm batch={batch} onUpdated={onUpdated} onCancel={vi.fn()} />);
    fireEvent.change(screen.getByLabelText('Stock change'), { target: { value: 'dates' } });
    fireEvent.change(screen.getByLabelText('Expiry date (optional)'), { target: { value: '2026-12-25' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Found expiry label' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save change' }));
    await vi.waitFor(() => expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({ expiresOn: '2026-12-25' }), 'Batch dates updated.'));
    expect(fetchMock).toHaveBeenCalledWith('/api/stock/batches/1/dates', expect.objectContaining({ method: 'PATCH',
      body: JSON.stringify({ receivedOn: '2026-12-21', expiresOn: '2026-12-25', expectedReceivedOn: '2026-12-21', expectedExpiresOn: null, reason: 'Found expiry label' }) }));
  });
});
