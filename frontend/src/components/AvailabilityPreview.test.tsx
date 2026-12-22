import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, expect, it, vi } from 'vitest';
import { AvailabilityPreview } from './AvailabilityPreview';
import type { CookingReceipt, RecipeAvailability, RecipeDetails } from '../api/recipes';

function PreviewHarness({ recipe, storageKey }: { recipe: RecipeDetails; storageKey: string }) {
  const [people, setPeople] = useState(String(recipe.baseServings));
  return <AvailabilityPreview recipe={recipe} storageKey={storageKey} people={people} onPeopleChange={setPeople} onReload={vi.fn()} />;
}

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

it('refreshes the preview for valid headcounts and explains shortages and fractional pieces', async () => {
  const recipe: RecipeDetails = { id: 7, revision: 1, baseServings: 2, title: 'Rice and eggs', archived: false,
    instructions: null, ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', quantity: '200' },
      { ingredientId: 2, ingredientName: 'Eggs', unit: 'PIECE', quantity: '1' }] };
  const fetchMock = vi.fn().mockImplementation(async (path: string) => {
    const people = Number(new URL(path, 'http://localhost').searchParams.get('people'));
    const compatible = people % 2 === 0;
    const shortage = Math.max(0, people * 100 - 300);
    const result: RecipeAvailability = {
      recipeId: 7, recipeRevision: 1, baseServings: 2, people, asOfDate: '2026-12-22',
      readyToCook: compatible && shortage === 0, suggestedPeople: compatible ? null : 2,
      ingredients: [
        { ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', baseQuantity: '200',
          requiredQuantity: String(people * 100), usableQuantity: '300', missingQuantity: String(shortage), compatible: true,
          deductions: [{ batchId: 12, expiresOn: '2026-12-23', quantity: String(Math.min(people * 100, 300)) }] },
        { ingredientId: 2, ingredientName: 'Eggs', unit: 'PIECE', baseQuantity: '1',
          requiredQuantity: String(people / 2), usableQuantity: '2', missingQuantity: '0', compatible,
          deductions: compatible ? [{ batchId: 13, expiresOn: null, quantity: String(people / 2) }] : [] },
      ],
    };
    return new Response(JSON.stringify(result), { status: 200 });
  });
  vi.stubGlobal('fetch', fetchMock);
  render(<PreviewHarness recipe={recipe} storageKey="preview-test" />);
  const input = screen.getByLabelText('Number of people');
  expect(input).toHaveValue(2);
  expect(await screen.findByText('All ingredients are available.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Confirm cooking' })).toBeEnabled();
  expect(screen.getByText('Batch #12 · Expires 2026-12-23 · 200 g')).toBeInTheDocument();
  fireEvent.change(input, { target: { value: '4' } });
  expect(await screen.findByRole('cell', { name: '400 g' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Confirm cooking' })).toBeDisabled();
  expect(screen.getByRole('cell', { name: '100 g' })).toBeInTheDocument();
  fireEvent.change(input, { target: { value: '0' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Enter a positive whole number');
  expect(fetchMock.mock.calls.some(([path]) => path.endsWith('people=0'))).toBe(false);
  fireEvent.change(input, { target: { value: '1' } });
  expect(await screen.findByText('Whole pieces required')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Confirm cooking' })).toBeDisabled();
  expect(screen.getByRole('cell', { name: '0.5 pcs' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Use 2 people' }));
  expect(await screen.findByText('All ingredients are available.')).toBeInTheDocument();
  expect(input).toHaveValue(2);
  expect(recipe.baseServings).toBe(2);
  expect(fetchMock.mock.calls.every(([, options]) => !options.method || options.method === 'GET')).toBe(true);
});

const cookingRecipe: RecipeDetails = {
  id: 8, revision: 2, baseServings: 2, title: 'Rice', archived: false, instructions: null,
  ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', quantity: '200' }],
};

function availability(ready: boolean): RecipeAvailability {
  return {
    recipeId: 8, recipeRevision: 2, baseServings: 2, people: 2, asOfDate: '2026-12-22',
    readyToCook: ready, suggestedPeople: null,
    ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', baseQuantity: '200',
      requiredQuantity: '200', usableQuantity: ready ? '250' : '50', missingQuantity: ready ? '0' : '150',
      compatible: true, deductions: [{ batchId: 12, expiresOn: null, quantity: ready ? '200' : '50' }] }],
  };
}

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status });
}

it('recovers a lost cooking response with the same request key after remounting', async () => {
  const storageKey = 'cooking-retry';
  const receipt: CookingReceipt = {
    id: 15, recipeId: 8, recipeRevision: 2, title: 'Rice', people: 2, cookedAt: '2026-12-22T09:00:00Z',
    ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', consumedQuantity: '200',
      remainingUsableQuantity: '50', batches: [{ batchId: 12, expiresOn: null, consumedQuantity: '200', remainingQuantity: '50' }] }],
  };
  const requests: string[] = [];
  const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
    if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
    if (path.endsWith('/cook')) {
      requests.push(options.body as string);
      if (requests.length === 1) throw new Error('Connection lost');
      return json(receipt);
    }
    return json(availability(requests.length === 0));
  });
  vi.stubGlobal('fetch', fetchMock);
  const first = render(<PreviewHarness recipe={cookingRecipe} storageKey={storageKey} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Confirm cooking' }));
  expect(await screen.findByRole('button', { name: 'Retry confirmation' })).toBeInTheDocument();
  expect(JSON.parse(sessionStorage.getItem(storageKey)!)).toEqual(JSON.parse(requests[0]));
  first.unmount();

  render(<PreviewHarness recipe={cookingRecipe} storageKey={storageKey} />);
  expect(screen.getByRole('heading', { name: 'Resume cooking confirmation' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Retry confirmation' }));
  expect(await screen.findByRole('heading', { name: 'Cooking confirmed' })).toBeInTheDocument();
  expect(requests).toHaveLength(2);
  expect(requests[1]).toBe(requests[0]);
  expect(screen.getByText('Batch #12 · 200 g consumed · 50 g remaining')).toBeInTheDocument();
  expect(sessionStorage.getItem(storageKey)).not.toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Plan another meal' }));
  expect(await screen.findByText('Cooking is blocked by shortages or fractional pieces.')).toBeInTheDocument();
  expect(sessionStorage.getItem(storageKey)).toBeNull();
  expect(screen.getByRole('button', { name: 'Confirm cooking' })).toBeDisabled();
});

it('refreshes stock after a rejected confirmation and clears its request key', async () => {
  const storageKey = 'cooking-conflict';
  let rejected = false;
  vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
    if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
    if (path.endsWith('/cook')) {
      rejected = true;
      return json({ detail: 'Stock changed or is insufficient.' }, 409);
    }
    return json(availability(!rejected));
  }));
  render(<PreviewHarness recipe={cookingRecipe} storageKey={storageKey} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Confirm cooking' }));
  expect(await screen.findByText('Stock changed or is insufficient.')).toBeInTheDocument();
  expect(await screen.findByText('Cooking is blocked by shortages or fractional pieces.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Confirm cooking' })).toBeDisabled();
  expect(sessionStorage.getItem(storageKey)).toBeNull();
});
