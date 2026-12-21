import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PantryPage } from './PantryPage';

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
}

afterEach(() => vi.unstubAllGlobals());

describe('ingredient catalog', () => {
  it('registers rice and displays its base unit', async () => {
    const catalog: Array<{ id: number; name: string; unit: string }> = [];
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (options.method === 'POST') {
        const request = JSON.parse(options.body as string);
        const created = { id: 1, ...request };
        catalog.push(created);
        return json(created, 201);
      }
      return json(catalog);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<PantryPage />);

    expect(await screen.findByText('No ingredients yet. Add an ingredient to get started.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Ingredient name'), { target: { value: 'Rice' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));

    expect(await screen.findByText('Rice registered.')).toBeInTheDocument();
    expect(await screen.findByRole('cell', { name: 'Rice' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: 'g' })).toBeInTheDocument();
  });

  it('preserves the submitted form after a duplicate ingredient error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'csrf-token', headerName: 'X-CSRF-TOKEN' });
      if (options.method === 'POST') return json({ detail: 'Ingredient already exists.', requestId: 'request-123' }, 409);
      return json([{ id: 1, name: 'Eggs', unit: 'PIECE' }]);
    }));
    render(<PantryPage />);

    expect(await screen.findByRole('cell', { name: 'Eggs' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Add ingredient' }));
    fireEvent.change(screen.getByLabelText('Ingredient name'), { target: { value: 'Eggs' } });
    fireEvent.change(screen.getByLabelText('Unit'), { target: { value: 'PIECE' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register ingredient' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ingredient already exists. (Request ID: request-123)');
    expect(screen.getByLabelText('Ingredient name')).toHaveValue('Eggs');
    expect(screen.getByLabelText('Unit')).toHaveValue('PIECE');
  });

  it('offers a retry when loading the catalog fails', async () => {
    vi.stubGlobal('fetch', vi.fn()
      .mockResolvedValueOnce(json({ detail: 'Could not load ingredients.' }, 500))
      .mockResolvedValueOnce(json([{ id: 2, name: 'Milk', unit: 'MILLILITRE' }])));
    render(<PantryPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load ingredients.');
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('cell', { name: 'Milk' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: 'ml' })).toBeInTheDocument();
  });
});
