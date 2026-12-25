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

export type StockMovementKind = 'RECEIPT' | 'CORRECTION' | 'DISCARD' | 'DATE_EDIT' | 'COOKING';

export interface StockMovement {
  id: number;
  batchId: number;
  ingredientName: string;
  unit: IngredientUnit;
  kind: StockMovementKind;
  deltaQty: string;
  reason: string;
  actorEmail: string;
  createdAt: string;
  dateChange: {
    receivedBefore: string;
    expiryBefore: string | null;
    receivedAfter: string;
    expiryAfter: string | null;
  } | null;
}

export const movementLabels: Record<StockMovementKind, string> = {
  RECEIPT: 'Receipt', CORRECTION: 'Correction', DISCARD: 'Discard', DATE_EDIT: 'Date edit', COOKING: 'Cooking',
};
