export type IngredientUnit = 'GRAM' | 'MILLILITRE' | 'PIECE';
export type QuantityUnit = IngredientUnit | 'KILOGRAM';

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

export const quantityUnitLabels: Record<QuantityUnit, string> = { ...ingredientUnitLabels, KILOGRAM: 'kg' };

export function quantityPattern(unit: QuantityUnit) {
  return unit === 'PIECE' ? '[0-9]+' : unit === 'KILOGRAM'
    ? '[0-9]+([.][0-9]{1,6})?' : '[0-9]+([.][0-9]{1,3})?';
}
