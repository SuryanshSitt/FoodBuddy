export type IngredientUnit = 'GRAM' | 'MILLILITRE' | 'PIECE';

export interface Ingredient {
  id: number;
  name: string;
  unit: IngredientUnit;
}

export const ingredientUnitLabels: Record<IngredientUnit, string> = {
  GRAM: 'g',
  MILLILITRE: 'ml',
  PIECE: 'pcs',
};
