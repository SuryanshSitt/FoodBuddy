import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { DishNutrition } from './DishNutrition';
import type { MacroProfile, RecipeDetails } from '../api/recipes';

afterEach(() => vi.unstubAllGlobals());

it('preserves estimates in the editor, hides stale scaling and keeps a rejected draft', async () => {
  const recipe: RecipeDetails = { id: 4, title: 'Rice', baseServings: 4, revision: 3, archived: false,
    instructions: null, ingredients: [] };
  const profile: MacroProfile = { recipeId: 4, recipeRevision: 3, baseServings: 4, people: 4,
    reviewedBaseServings: 2, complete: false, needsReview: true, estimated: true,
    base: { protein: '20.125', carbohydrate: '80', fat: '12' },
    baseDisplay: { protein: '20.1', carbohydrate: '80.0', fat: '12.0' },
    perServing: null, selected: null };
  const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
    if (path === '/api/auth/csrf') return new Response(JSON.stringify({ token: 'token', headerName: 'X-CSRF-TOKEN' }));
    if (options.method === 'PUT') return new Response(JSON.stringify({ detail: 'Recipe changed.' }), { status: 409 });
    return new Response(JSON.stringify(profile));
  });
  vi.stubGlobal('fetch', fetchMock);
  render(<DishNutrition recipe={recipe} people={4} onSaved={vi.fn()} onReload={vi.fn()} onLogPortion={vi.fn()} />);
  expect(await screen.findByText('Previous totals (2 servings)')).toBeInTheDocument();
  expect(screen.queryByText('One serving')).not.toBeInTheDocument();
  expect(screen.queryByText('Selected (4 people)')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Log portion' })).toBeDisabled();
  expect(screen.getByText('Originally estimated by Gemini. Review the values against your ingredients.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Review nutrition' }));
  expect(screen.getByLabelText('Protein (g)')).toHaveValue(20.125);
  fireEvent.change(screen.getByLabelText('Protein (g)'), { target: { value: '40.25' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save nutrition' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Recipe changed.');
  expect(screen.getByLabelText('Protein (g)')).toHaveValue(40.25);
  expect(screen.getByRole('button', { name: 'Reload latest recipe' })).toBeInTheDocument();
});
