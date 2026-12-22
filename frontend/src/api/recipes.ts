import type { IngredientUnit } from './ingredients';

export interface RecipeSummary {
  id: number;
  title: string;
  baseServings: number;
  revision: number;
  archived: boolean;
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
  macros?: { protein: number; carbohydrate: number; fat: number; needsReview: boolean } | null;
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

export interface RecipeDraft {
  title: string;
  baseServings: string;
  instructions: string;
  ingredients: { ingredientId: string; quantity: string }[];
}
