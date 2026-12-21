import type { IngredientUnit } from './ingredients';

export interface StockSummary {
  ingredientId: number;
  ingredientName: string;
  unit: IngredientUnit;
  totalQty: string;
  usableQty: string;
}

export interface StockBatch {
  id: number;
  ingredientId: number;
  ingredientName: string;
  unit: IngredientUnit;
  remainingQty: string;
  receivedOn: string;
  expiresOn: string | null;
  expired: boolean;
}

export interface StockPage<T> {
  items: T[];
  page: number;
  totalPages: number;
  totalElements: number;
  businessDate: string;
}
