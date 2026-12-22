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
    const totals = entries[0]?.totals ?? { protein: '0.0', carbohydrate: '0.0', fat: '0.0' };
    return json({ date, entries, totals, progress: { effectiveDate: null,
      ...Object.fromEntries(Object.entries(totals).map(([key, consumed]) => [
        key, { consumed, target: null, percentage: null, remaining: null, above: null, status: 'UNSET' },
      ])) } });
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

it('uses the applicable dated goal and shows exact progress, exceeded goals and an unset target', async () => {
  const today = '2020-01-02';
  const tomorrow = '2020-01-03';
  const profile = { id: 1, email: 'member@example.com', today, date: today,
    goals: { effectiveDate: today, targets: { protein: '60', carbohydrate: '200', fat: null } },
    goalHistory: [
      { effectiveDate: tomorrow, targets: { protein: '70', carbohydrate: '200', fat: null } },
      { effectiveDate: today, targets: { protein: '60', carbohydrate: '200', fat: null } },
    ] };
  vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
    if (path === '/api/auth/me') return json({ id: 1, email: profile.email, household: null });
    if (path.startsWith('/api/profiles/me')) return json(profile);
    const date = new URL(path, 'http://localhost').searchParams.get('date');
    const future = date === tomorrow;
    return json({
      date, entries: [], totals: { protein: future ? '0.0' : '65.0', carbohydrate: '0.0', fat: future ? '0.0' : '9.0' },
      progress: {
        effectiveDate: date,
        protein: { consumed: future ? '0.0' : '65.0', target: future ? '70' : '60', percentage: future ? '0.0' : '108.3',
          remaining: future ? '70.0' : '0.0', above: future ? '0.0' : '5.0', status: future ? 'REMAINING' : 'EXCEEDED' },
        carbohydrate: { consumed: '0.0', target: '200', percentage: '0.0', remaining: '200.0', above: '0.0', status: 'REMAINING' },
        fat: { consumed: future ? '0.0' : '9.0', target: null, percentage: null, remaining: null, above: null, status: 'UNSET' },
      },
    });
  }));
  render(<MemoryRouter initialEntries={[`/diary?date=${today}`]}><App /></MemoryRouter>);
  expect(await screen.findByText('65.0 of 60 g')).toBeInTheDocument();
  expect(screen.getByText('5.0 g above goal')).toBeInTheDocument();
  expect(screen.getByText('108.3% of goal')).toBeInTheDocument();
  expect(screen.getByRole('progressbar', { name: 'Protein goal progress' })).toHaveValue(100);
  expect(screen.getByText('9.0 g')).toBeInTheDocument();
  expect(screen.getByText('No goal set')).toBeInTheDocument();
  expect(screen.queryByRole('progressbar', { name: 'Fat goal progress' })).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Diary date'), { target: { value: tomorrow } });
  expect(await screen.findByText('0.0 of 70 g')).toBeInTheDocument();
  expect(screen.getByText('70.0 g remaining')).toBeInTheDocument();
  expect(screen.getByText(`Goals effective ${tomorrow}`)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('link', { name: 'Edit goals' }));
  expect(await screen.findByLabelText('Effective date')).toHaveValue(tomorrow);
  expect(screen.getByLabelText('Protein goal (g)')).toHaveValue(70);
});
