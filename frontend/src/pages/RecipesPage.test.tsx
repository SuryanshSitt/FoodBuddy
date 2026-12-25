import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { MacroTotals, RecipeDetails } from '../api/recipes';
import { RecipeEditor } from '../components/RecipeEditor';
import { NewRecipePage, RecipeDetailPage } from './RecipeDetailPage';
import { RecipesPage } from './RecipesPage';
import { GenerateRecipePage } from './GenerateRecipePage';
import { DiaryPage } from './DiaryPage';

vi.mock('../components/AuthProvider', () => ({
  useAuth: () => ({ account: { id: 1, household: { id: 1 } } }),
}));

const ingredients = [{ id: 1, name: 'Rice', unit: 'GRAM' }, { id: 2, name: 'Peas', unit: 'GRAM' }];

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('recipe management', () => {
  it('automatically loads pantry suggestions and filters by time and difficulty', async () => {
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
      if (path.startsWith('/api/recipes/suggestions')) return json({ status: 'READY', message: null, recipes: [
        { id: 1, title: 'Quick rice', baseServings: 2, revision: 1, archived: false, cookingMinutes: 10, difficulty: 'EASY' },
        { id: 2, title: 'Slow rice', baseServings: 2, revision: 1, archived: false, cookingMinutes: 45, difficulty: 'HARD' },
      ] });
      return json({ items: [], page: 0, totalPages: 0, totalElements: 0 });
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><RecipesPage /></MemoryRouter>);
    expect(await screen.findByRole('link', { name: 'Quick rice' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Slow rice' })).toBeInTheDocument();
    const people = screen.getByLabelText('Number of people');
    expect(people).toHaveValue(1);
    expect(screen.queryByText(/2 servings/)).not.toBeInTheDocument();
    fireEvent.change(people, { target: { value: '3' } });
    expect(screen.getByRole('link', { name: 'Quick rice' })).toHaveAttribute('href', '/recipes/1?people=3');
    expect(fetchMock.mock.calls.filter(([path]) => path.startsWith('/api/recipes/suggestions'))).toHaveLength(1);
    expect(screen.queryByRole('link', { name: 'New recipe' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Generate recipe' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Cooking time'), { target: { value: '15' } });
    expect(screen.queryByRole('link', { name: 'Slow rice' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Cooking time'), { target: { value: 'ANY' } });
    fireEvent.change(screen.getByLabelText('Difficulty'), { target: { value: 'HARD' } });
    expect(screen.getByRole('link', { name: 'Slow rice' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Quick rice' })).not.toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith('/api/recipes/suggestions?retry=false', expect.objectContaining({ method: 'POST' }));
  });

  it('opens a saved recipe at the count chosen in Recipes and scales the quantities locally through the API', async () => {
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/recipes/6') return json({ id: 6, revision: 1, title: 'Rice bowl', baseServings: 3, archived: false,
        instructions: 'Cook the rice.', ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', quantity: '300' }] });
      const people = Number(new URL(path, 'http://localhost').searchParams.get('people'));
      if (path.startsWith('/api/recipes/6/macros')) {
        const totals = { protein: '10', carbohydrate: '20', fat: '0' };
        return json({ recipeId: 6, recipeRevision: 1, baseServings: 3, people, needsReview: false, complete: true,
          baseDisplay: totals, perServing: totals, selected: { ...totals, protein: String(people * 10) } });
      }
      return json({ recipeId: 6, recipeRevision: 1, baseServings: 3, people, readyToCook: true, suggestedPeople: null,
        ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', requiredQuantity: String(people * 100),
          usableQuantity: '500', missingQuantity: '0', compatible: true, deductions: [] }] });
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter initialEntries={['/recipes/6?people=4']}><Routes>
      <Route path="/recipes/:id" element={<RecipeDetailPage />} />
    </Routes></MemoryRouter>);
    expect(await screen.findByRole('cell', { name: '400 g' })).toBeInTheDocument();
    expect(screen.getByLabelText('Number of people')).toHaveValue(4);
    expect(screen.queryByRole('cell', { name: '300 g' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Number of people'), { target: { value: '1' } });
    expect(await screen.findByRole('cell', { name: '100 g' })).toBeInTheDocument();
    expect(screen.queryByRole('cell', { name: '400 g' })).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.every(([path]) => path.startsWith('/api/recipes/6'))).toBe(true);
  });

  it('logs a personal portion through the recipe and opens the selected diary date', async () => {
    const recipe: RecipeDetails = { id: 5, title: 'Rice', baseServings: 2, revision: 2, archived: false, instructions: null,
      ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', quantity: '200' }] };
    const entry = { id: 1, recipeId: 5, recipeRevision: 2, baseServings: 2, dishName: 'Rice',
      portions: '1.5', consumptionDate: '2020-01-02', revision: 1,
      snapshotBaseTotals: { protein: '20', carbohydrate: '80', fat: '12' },
      perServing: { protein: '10.0', carbohydrate: '40.0', fat: '6.0' },
      totals: { protein: '15.0', carbohydrate: '60.0', fat: '9.0' } };
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/auth/csrf') return json({ token: 'token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/recipes/5') return json(recipe);
      if (path.startsWith('/api/recipes/5/macros')) return json({
        recipeId: 5, recipeRevision: 2, baseServings: 2, people: 2, reviewedBaseServings: 2,
        complete: true, estimated: false, needsReview: false, base: entry.snapshotBaseTotals,
        baseDisplay: { protein: '20.0', carbohydrate: '80.0', fat: '12.0' }, perServing: entry.perServing,
        selected: { protein: '20.0', carbohydrate: '80.0', fat: '12.0' },
      });
      if (path === '/api/intake') return json(entry, 201);
      if (path === '/api/intake?date=2020-01-02') return json({ date: entry.consumptionDate, entries: [entry], totals: entry.totals,
        progress: { effectiveDate: null, ...Object.fromEntries(Object.entries(entry.totals).map(([key, consumed]) => [
          key, { consumed, target: null, percentage: null, remaining: null, above: null, status: 'UNSET' },
        ])) } });
      return json({ recipeId: 5, recipeRevision: 2, people: 2, baseServings: 2, asOfDate: '2026-12-22',
        readyToCook: false, suggestedPeople: null, ingredients: [] });
    });
    vi.stubGlobal('fetch', fetchMock);
    // JSDOM does not implement native dialog methods.
    const originalShow = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
    const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');
    Object.defineProperty(HTMLDialogElement.prototype, 'showModal', {
      configurable: true, value: function (this: HTMLDialogElement) { this.setAttribute('open', ''); },
    });
    Object.defineProperty(HTMLDialogElement.prototype, 'close', {
      configurable: true, value: function (this: HTMLDialogElement) { this.removeAttribute('open'); },
    });
    const rendered = render(<MemoryRouter initialEntries={['/recipes/5']}><Routes>
      <Route path="/recipes/:id" element={<RecipeDetailPage />} />
      <Route path="/diary" element={<DiaryPage />} />
    </Routes></MemoryRouter>);
    try {
      fireEvent.click(await screen.findByRole('button', { name: 'Log portion' }));
      const dialog = screen.getByRole('dialog', { name: 'Log portion' });
      fireEvent.change(within(dialog).getByLabelText('Portion (servings)'), { target: { value: '1.5' } });
      fireEvent.change(within(dialog).getByLabelText('Consumption date'), { target: { value: '2020-01-02' } });
      fireEvent.click(within(dialog).getByRole('button', { name: 'Log portion' }));
      expect(await screen.findByRole('heading', { name: 'Diary' })).toBeInTheDocument();
      expect(await screen.findByText('1.5 servings')).toBeInTheDocument();
      expect(screen.getByLabelText('Diary date')).toHaveValue('2020-01-02');
      expect(fetchMock).toHaveBeenCalledWith('/api/intake', expect.objectContaining({ method: 'POST',
        body: JSON.stringify({ recipeId: 5, expectedRecipeRevision: 2, portions: '1.5', consumptionDate: '2020-01-02' }) }));
      expect(fetchMock.mock.calls.some(([path]) => path.endsWith('/cook'))).toBe(false);
    } finally {
      rendered.unmount();
      if (originalShow) Object.defineProperty(HTMLDialogElement.prototype, 'showModal', originalShow);
      else Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal');
      if (originalClose) Object.defineProperty(HTMLDialogElement.prototype, 'close', originalClose);
      else Reflect.deleteProperty(HTMLDialogElement.prototype, 'close');
    }
  });

  it('saves unknown and zero macro values and scales nutrition using the cooking headcount', async () => {
    let recipe: RecipeDetails = { id: 3, title: 'Rice', baseServings: 2, revision: 1, archived: false, instructions: null,
      ingredients: [{ ingredientId: 1, ingredientName: 'Rice', unit: 'GRAM', quantity: '200' }] };
    let totals: MacroTotals = { protein: null, carbohydrate: null, fat: null };
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/recipes/3') return json(recipe);
      const people = Number(new URL(path, 'http://localhost').searchParams.get('people')) || 2;
      if (path.startsWith('/api/recipes/3/macros')) {
        if (options.method === 'PUT') {
          const request = JSON.parse(options.body as string);
          expect(request.expectedRevision).toBe(recipe.revision);
          totals = { protein: request.protein, carbohydrate: request.carbohydrate, fat: request.fat };
          recipe = { ...recipe, revision: recipe.revision + 1 };
        }
        const scale = (factor: number): MacroTotals => ({
          protein: totals.protein === null ? null : (Number(totals.protein) * factor).toFixed(1),
          carbohydrate: totals.carbohydrate === null ? null : (Number(totals.carbohydrate) * factor).toFixed(1),
          fat: totals.fat === null ? null : (Number(totals.fat) * factor).toFixed(1),
        });
        return json({ recipeId: 3, recipeRevision: recipe.revision, baseServings: 2, people,
          reviewedBaseServings: 2, complete: Object.values(totals).every(value => value !== null),
          needsReview: false, estimated: false, base: totals, baseDisplay: scale(1), perServing: scale(0.5), selected: scale(people / 2) });
      }
      return json({ recipeId: 3, recipeRevision: recipe.revision, baseServings: 2, people, asOfDate: '2026-12-22',
        readyToCook: false, suggestedPeople: null, ingredients: [] });
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter initialEntries={['/recipes/3']}><Routes><Route path="/recipes/:id" element={<RecipeDetailPage />} /></Routes></MemoryRouter>);
    fireEvent.click(await screen.findByRole('button', { name: 'Edit nutrition' }));
    fireEvent.change(screen.getByLabelText('Protein (g)'), { target: { value: '20' } });
    fireEvent.change(screen.getByLabelText('Carbohydrate (g)'), { target: { value: '80' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save nutrition' }));
    expect(await screen.findByText('Nutrition saved.')).toBeInTheDocument();
    expect(await screen.findByText('Nutrition incomplete. Enter all three macros to enable portion logging.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log portion' })).toBeDisabled();
    expect(totals.fat).toBeNull();
    fireEvent.click(await screen.findByRole('button', { name: 'Edit nutrition' }));
    expect(screen.getByLabelText('Fat (g)')).toHaveValue(null);
    fireEvent.change(screen.getByLabelText('Fat (g)'), { target: { value: '0' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save nutrition' }));
    expect(await screen.findByText('Nutrition complete.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log portion' })).toBeEnabled();
    expect(totals.fat).toBe('0');
    fireEvent.change(screen.getByLabelText('Number of people'), { target: { value: '4' } });
    const selected = await screen.findByRole('row', { name: 'Selected (4 people) 40.0 g 160.0 g 0.0 g' });
    expect(within(selected).getByRole('cell', { name: '40.0 g' })).toBeInTheDocument();
    expect(screen.getByRole('row', { name: 'One serving 10.0 g 40.0 g 0.0 g' })).toBeInTheDocument();
    expect(screen.getByRole('row', { name: 'Base (2 servings) 20.0 g 80.0 g 0.0 g' })).toBeInTheDocument();
    expect(recipe.revision).toBe(3);
    expect(recipe.baseServings).toBe(2);
  });

  it('reviews the generated draft and sends edited macro totals only on save', async () => {
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/auth/csrf') return json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/recipes/generate') return json({
        title: 'Omelette', baseServings: 2, instructions: 'Cook eggs.',
        ingredients: [{ name: 'Eggs', unit: 'PIECE', quantity: 2 }],
        macros: { protein: 12, carbohydrate: 1, fat: 10 },
      });
      return json({ id: 42 }, 201);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter initialEntries={['/recipes/generate']}><Routes>
      <Route path="/recipes/generate" element={<GenerateRecipePage />} />
      <Route path="/recipes/:id" element={<h1>Saved recipe</h1>} />
    </Routes></MemoryRouter>);
    fireEvent.change(screen.getByLabelText('Dish name'), { target: { value: 'Omelette' } });
    fireEvent.click(screen.getByRole('button', { name: 'Generate with Gemini' }));
    expect(await screen.findByRole('heading', { name: 'Review generated recipe' })).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([path]) => path === '/api/recipes/generated')).toBe(false);
    fireEvent.change(screen.getByLabelText('Protein (g)'), { target: { value: '13.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save reviewed recipe' }));
    expect(await screen.findByRole('heading', { name: 'Saved recipe' })).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith('/api/recipes/generated', expect.objectContaining({
      method: 'POST', body: expect.stringContaining('"protein":"13.5"'),
    }));
  });

  it('creates, edits, views and archives a two-serving recipe', async () => {
    let recipe: RecipeDetails | null = null;
    const fetchMock = vi.fn().mockImplementation(async (path: string, options: RequestInit) => {
      if (path === '/api/auth/csrf') return json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/ingredients') return json(ingredients);
      if (path.startsWith('/api/recipes/suggestions')) return json({ status: 'EMPTY', message: 'Add usable groceries to get recipe suggestions.', recipes: [] });
      if (path === '/api/recipes' && options.method === 'POST' || path === '/api/recipes/1' && options.method === 'PUT') {
        const request = JSON.parse(options.body as string);
        recipe = { id: 1, title: request.title, baseServings: Number(request.baseServings), instructions: request.instructions,
          revision: recipe ? recipe.revision + 1 : 1, archived: false,
          ingredients: request.ingredients.map((line: { ingredientId: number; quantity: string }) => ({
            ingredientId: line.ingredientId, ingredientName: ingredients.find(value => value.id === line.ingredientId)?.name,
            quantity: line.quantity, unit: 'GRAM',
          })) };
        return json(recipe, options.method === 'POST' ? 201 : 200);
      }
      if (path === '/api/recipes/1/archive') {
        recipe = { ...recipe!, revision: recipe!.revision + 1, archived: true };
        return json(recipe);
      }
      if (path === '/api/recipes/1') return json(recipe);
      if (path.startsWith('/api/recipes/1/availability')) {
        const people = Number(new URL(path, 'http://localhost').searchParams.get('people'));
        return json({ recipeId: 1, recipeRevision: recipe!.revision, baseServings: recipe!.baseServings,
          people, readyToCook: false, suggestedPeople: null, ingredients: recipe!.ingredients.map(line => ({
            ...line, requiredQuantity: String(Number(line.quantity) * people / recipe!.baseServings),
            usableQuantity: '0', missingQuantity: String(Number(line.quantity) * people / recipe!.baseServings),
            compatible: true, deductions: [],
          })) });
      }
      if (path.startsWith('/api/recipes/1/macros')) {
        const empty = { protein: null, carbohydrate: null, fat: null };
        return json({ recipeId: 1, recipeRevision: recipe!.revision, baseServings: recipe!.baseServings,
          people: Number(new URL(path, 'http://localhost').searchParams.get('people')) || recipe!.baseServings,
          complete: false, needsReview: false, estimated: false, reviewedBaseServings: null,
          base: empty, baseDisplay: empty, perServing: empty, selected: empty });
      }
      const items = recipe && (!recipe.archived || path.includes('includeArchived=true')) ? [recipe] : [];
      return json({ items, page: 0, totalPages: items.length ? 1 : 0, totalElements: items.length });
    });
    vi.stubGlobal('fetch', fetchMock);
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    render(<MemoryRouter initialEntries={['/recipes/new']}><Routes>
      <Route path="/recipes" element={<RecipesPage />} />
      <Route path="/recipes/new" element={<NewRecipePage />} />
      <Route path="/recipes/:id" element={<RecipeDetailPage />} />
    </Routes></MemoryRouter>);

    fireEvent.change(await screen.findByLabelText('Recipe title'), { target: { value: 'Rice and peas' } });
    fireEvent.change(screen.getByLabelText('Ingredient 1'), { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('Quantity 1 (g)'), { target: { value: '200' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add another ingredient' }));
    fireEvent.change(screen.getByLabelText('Ingredient 2'), { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Quantity 2 (g)'), { target: { value: '100' } });
    fireEvent.change(screen.getByLabelText('Instructions (optional)'), { target: { value: 'Cook together.' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save recipe' }));

    expect(await screen.findByRole('heading', { name: 'Rice and peas' })).toBeInTheDocument();
    expect(screen.getByLabelText('Number of people')).toHaveValue(1);
    expect(await screen.findByRole('row', { name: 'Rice 100 g 0 g 100 g' })).toBeInTheDocument();
    expect(screen.getByRole('row', { name: 'Peas 50 g 0 g 50 g' })).toBeInTheDocument();
    expect(screen.getByText('Cook together.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Edit recipe' }));
    fireEvent.change(await screen.findByLabelText('Recipe title'), { target: { value: 'Rice and peas for three' } });
    fireEvent.change(screen.getByLabelText('Base servings'), { target: { value: '3' } });
    fireEvent.change(screen.getByLabelText('Quantity 1 (g)'), { target: { value: '300' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByRole('heading', { name: 'Rice and peas for three' })).toBeInTheDocument();
    expect(screen.getByLabelText('Number of people')).toHaveValue(1);
    expect(await screen.findByRole('row', { name: 'Rice 100 g 0 g 100 g' })).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith('/api/recipes/1', expect.objectContaining({ method: 'PUT', body: expect.stringContaining('"expectedRevision":1') }));

    fireEvent.click(screen.getByRole('button', { name: 'Archive recipe' }));
    expect(await screen.findByText('Recipe archived.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit recipe' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('link', { name: 'Back to recipes' }));
    fireEvent.click(await screen.findByText('Saved recipes'));
    expect(await screen.findByText('No saved recipes yet.')).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Include archived recipes'));
    expect(await screen.findByRole('link', { name: 'Rice and peas for three' })).toBeInTheDocument();
    expect(screen.getByText('3 servings · Archived')).toBeInTheDocument();
  });

  it('preserves a recipe draft after a validation error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/ingredients') return json(ingredients);
      if (path === '/api/auth/csrf') return json({ token: 'test-token', headerName: 'X-CSRF-TOKEN' });
      return json({ detail: 'Invalid ingredient quantity.', requestId: 'recipe-request' }, 400);
    }));
    render(<MemoryRouter><RecipeEditor onSaved={vi.fn()} onCancel={vi.fn()} /></MemoryRouter>);
    fireEvent.change(await screen.findByLabelText('Recipe title'), { target: { value: 'Rice' } });
    fireEvent.change(screen.getByLabelText('Ingredient 1'), { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('Quantity 1 (g)'), { target: { value: '200' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save recipe' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid ingredient quantity. (Request ID: recipe-request)');
    expect(screen.getByLabelText('Recipe title')).toHaveValue('Rice');
    expect(screen.getByLabelText('Quantity 1 (g)')).toHaveValue(200);
  });
});
