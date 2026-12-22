import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, expect, it, vi } from 'vitest';
import { App } from '../App';
import type { IntakeEntry } from '../api/intake';

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status });
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it('keeps a personal diary accessible without a household and corrects, moves and removes portions', async () => {
  let entry: IntakeEntry | null = { id: 10, recipeId: 5, recipeRevision: 2, baseServings: 2,
    dishName: 'Rice', portions: '1.5', consumptionDate: '2020-01-02', revision: 1,
    snapshotBaseTotals: { protein: '20', carbohydrate: '80', fat: '12' },
    perServing: { protein: '10.0', carbohydrate: '40.0', fat: '6.0' },
    totals: { protein: '15.0', carbohydrate: '60.0', fat: '9.0' } };
  const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
    if (path === '/api/auth/me') return json({ id: 1, email: 'member@example.com', household: null });
    if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
    if (path === '/api/intake/10' && options.method === 'PUT') {
      const request = JSON.parse(options.body as string);
      expect(request.expectedRevision).toBe(1);
      entry = { ...entry!, portions: request.portions, consumptionDate: request.consumptionDate, revision: 2,
        totals: { protein: '10.0', carbohydrate: '40.0', fat: '6.0' } };
      return json(entry);
    }
    if (path === '/api/intake/10?expectedRevision=2' && options.method === 'DELETE') {
      entry = null;
      return new Response(null, { status: 204 });
    }
    const date = new URL(path, 'http://localhost').searchParams.get('date');
    const entries = entry?.consumptionDate === date ? [entry] : [];
    return json({ date, entries, totals: entries[0]?.totals ?? { protein: '0.0', carbohydrate: '0.0', fat: '0.0' } });
  });
  vi.stubGlobal('fetch', fetchMock);
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  render(<MemoryRouter initialEntries={['/diary?date=2020-01-02']}><App /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Diary' })).toBeInTheDocument();
  const meals = await screen.findByRole('heading', { name: 'Meals eaten' });
  const panel = within(meals.closest('section')!);
  expect(panel.getByText('Rice')).toBeInTheDocument();
  expect(panel.getByText('15.0 g')).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: 'Log from a recipe' })).not.toBeInTheDocument();
  fireEvent.click(panel.getByRole('button', { name: 'Edit portion' }));
  fireEvent.change(screen.getByLabelText('Portion (servings)'), { target: { value: '1' } });
  fireEvent.change(screen.getByLabelText('Consumption date'), { target: { value: '2020-01-01' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save correction' }));
  expect(await screen.findByText('Diary entry updated.')).toBeInTheDocument();
  expect(await screen.findByText('1 serving')).toBeInTheDocument();
  expect(screen.getByLabelText('Diary date')).toHaveValue('2020-01-01');
  expect(screen.getAllByText('10.0 g')).toHaveLength(2);
  fireEvent.change(screen.getByLabelText('Diary date'), { target: { value: '2020-01-02' } });
  expect(await screen.findByText('No portions logged for this date.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Diary date'), { target: { value: '2020-01-01' } });
  fireEvent.click(await screen.findByRole('button', { name: 'Remove portion' }));
  expect(await screen.findByText('Diary entry removed.')).toBeInTheDocument();
  expect(await screen.findByText('No portions logged for this date.')).toBeInTheDocument();
  expect(screen.getAllByText('0.0 g')).toHaveLength(3);
});
