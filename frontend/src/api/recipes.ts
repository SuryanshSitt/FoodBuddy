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
