import type { IngredientUnit } from './ingredients';

export interface RecipeSummary {
  id: number;
  title: string;
  baseServings: number;
  revision: number;
  archived: boolean;
  cookingMinutes?: number | null;
  difficulty?: 'EASY' | 'MEDIUM' | 'HARD' | null;
}

export interface PantrySuggestions {
  status: 'EMPTY' | 'GENERATING' | 'READY' | 'FAILED';
  message: string | null;
  recipes: RecipeSummary[];
}

export interface RecipeLine {
  ingredientId: number;
  ingredientName: string;
  unit: IngredientUnit;
  quantity: string;
}

export interface RecipeDetails extends RecipeSummary {
  instructions: string | null;
  ingredients: RecipeLine[];
  macros?: { protein: number | null; carbohydrate: number | null; fat: number | null; needsReview: boolean } | null;
}

export interface MacroTotals {
  protein: string | null;
  carbohydrate: string | null;
  fat: string | null;
}

export interface MacroProfile {
  recipeId: number;
  recipeRevision: number;
  baseServings: number;
  people: number;
  reviewedBaseServings: number | null;
  complete: boolean;
  needsReview: boolean;
  estimated: boolean;
  base: MacroTotals;
  baseDisplay: MacroTotals;
  perServing: MacroTotals | null;
  selected: MacroTotals | null;
}

export interface GeneratedRecipeDraft {
  title: string;
  baseServings: string;
  instructions: string;
  ingredients: { name: string; unit: IngredientUnit; quantity: string }[];
  macros: { protein: string; carbohydrate: string; fat: string };
}

export interface RecipeCatalog {
  items: RecipeSummary[];
  page: number;
  totalPages: number;
  totalElements: number;
}

export interface RecipeAvailability {
  recipeId: number;
  recipeRevision: number;
  baseServings: number;
  people: number;
  asOfDate: string;
  readyToCook: boolean;
  suggestedPeople: number | null;
  ingredients: {
    ingredientId: number;
    ingredientName: string;
    unit: IngredientUnit;
    baseQuantity: string;
    requiredQuantity: string;
    usableQuantity: string;
    missingQuantity: string;
    compatible: boolean;
    deductions: { batchId: number; expiresOn: string | null; quantity: string }[];
  }[];
}

export interface CookingRequest {
  people: number;
  expectedRevision: number;
  requestKey: string;
}

export interface CookingReceipt {
  id: number;
  recipeId: number;
  recipeRevision: number;
  title: string;
  people: number;
  cookedAt: string;
  ingredients: {
    ingredientId: number;
    ingredientName: string;
    unit: IngredientUnit;
    consumedQuantity: string;
    remainingUsableQuantity: string;
    batches: { batchId: number; expiresOn: string | null; consumedQuantity: string; remainingQuantity: string }[];
  }[];
}

export interface RecipeDraft {
  title: string;
  baseServings: string;
  instructions: string;
  ingredients: { ingredientId: string; quantity: string }[];
}
