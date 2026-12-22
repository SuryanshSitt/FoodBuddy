import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { NutrientGoalsPanel } from './NutrientGoalsPanel';
import type { GoalSet } from '../api/goals';

afterEach(() => vi.unstubAllGlobals());

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status });
}

it('saves optional personal targets, schedules a new date and edits only that date', async () => {
  const today = '2020-01-02';
  const tomorrow = '2020-01-03';
  const account = { id: 1, email: 'member@example.com', household: null };
  let history: GoalSet[] = [];
  const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
    if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
    if (options.method === 'PUT') {
      const request = JSON.parse(options.body as string);
      const goal: GoalSet = { effectiveDate: request.effectiveDate, targets: {
        protein: request.protein, carbohydrate: request.carbohydrate, fat: request.fat,
      } };
      history = [goal, ...history.filter(value => value.effectiveDate !== goal.effectiveDate)]
        .sort((left, right) => right.effectiveDate.localeCompare(left.effectiveDate));
    }
    return json({ id: 1, email: account.email, today, date: today,
      goals: history.find(goal => goal.effectiveDate <= today) ?? null, goalHistory: history });
  });
  vi.stubGlobal('fetch', fetchMock);
  render(<NutrientGoalsPanel account={account} requestedDate={null} />);
  expect(await screen.findByLabelText('Effective date')).toHaveValue(today);
  expect(screen.getByLabelText('Effective date')).toHaveAttribute('min', today);
  fireEvent.change(screen.getByLabelText('Protein goal (g)'), { target: { value: '60' } });
  fireEvent.change(screen.getByLabelText('Carbohydrate goal (g)'), { target: { value: '200' } });
  fireEvent.change(screen.getByLabelText('Fat goal (g)'), { target: { value: '50' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save goals' }));
  expect(await screen.findByText(`Goals saved effective ${today}.`)).toBeInTheDocument();
  const current = within(screen.getByText(`Effective ${today}`).closest('li')!);
  expect(current.getByText('Current')).toBeInTheDocument();
  expect(current.getByText('60 g')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Effective date'), { target: { value: tomorrow } });
  expect(screen.getByLabelText('Protein goal (g)')).toHaveValue(60);
  fireEvent.change(screen.getByLabelText('Protein goal (g)'), { target: { value: '70' } });
  fireEvent.change(screen.getByLabelText('Fat goal (g)'), { target: { value: '' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save goals' }));
  expect(await screen.findByText(`Goals saved effective ${tomorrow}.`)).toBeInTheDocument();
  const future = within(screen.getByText(`Effective ${tomorrow}`).closest('li')!);
  expect(future.getByText('Scheduled')).toBeInTheDocument();
  expect(future.getByText('70 g')).toBeInTheDocument();
  expect(future.getByText('Unset')).toBeInTheDocument();
  expect(current.getByText('60 g')).toBeInTheDocument();
  fireEvent.click(future.getByRole('button', { name: `Edit goals for ${tomorrow}` }));
  expect(screen.getByLabelText('Fat goal (g)')).toHaveValue(null);
  fireEvent.change(screen.getByLabelText('Protein goal (g)'), { target: { value: '75' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save goals' }));
  expect(await screen.findByText('75 g')).toBeInTheDocument();
  expect(history).toHaveLength(2);
  expect(history.find(goal => goal.effectiveDate === today)?.targets.protein).toBe('60');
});
