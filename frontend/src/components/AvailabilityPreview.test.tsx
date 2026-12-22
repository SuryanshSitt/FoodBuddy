import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { AvailabilityPreview } from './AvailabilityPreview';
import type { RecipeAvailability, RecipeDetails } from '../api/recipes';

afterEach(() => vi.unstubAllGlobals());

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
  render(<AvailabilityPreview recipe={recipe} onReload={vi.fn()} />);
  const input = screen.getByLabelText('Number of people');
  expect(input).toHaveValue(2);
  expect(await screen.findByText('All ingredients are available.')).toBeInTheDocument();
  expect(screen.getByText('Batch #12 · Expires 2026-12-23 · 200 g')).toBeInTheDocument();
  fireEvent.change(input, { target: { value: '4' } });
  expect(await screen.findByRole('cell', { name: '400 g' })).toBeInTheDocument();
  expect(screen.getByRole('cell', { name: '100 g' })).toBeInTheDocument();
  fireEvent.change(input, { target: { value: '0' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Enter a positive whole number');
  expect(fetchMock.mock.calls.some(([path]) => path.endsWith('people=0'))).toBe(false);
  fireEvent.change(input, { target: { value: '1' } });
  expect(await screen.findByText('Whole pieces required')).toBeInTheDocument();
  expect(screen.getByRole('cell', { name: '0.5 pcs' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Use 2 people' }));
  expect(await screen.findByText('All ingredients are available.')).toBeInTheDocument();
  expect(input).toHaveValue(2);
  expect(recipe.baseServings).toBe(2);
  expect(fetchMock.mock.calls.every(([, options]) => !options.method || options.method === 'GET')).toBe(true);
});
