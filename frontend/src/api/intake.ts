import type { DailyGoalProgress } from './goals';

export interface IntakeTotals {
  protein: string;
  carbohydrate: string;
  fat: string;
}

export interface IntakeEntry {
  id: number;
  recipeId: number;
  recipeRevision: number;
  dishName: string;
  baseServings: number;
  portions: string;
  consumptionDate: string;
  revision: number;
  snapshotBaseTotals: IntakeTotals;
  perServing: IntakeTotals;
  totals: IntakeTotals;
}

export interface IntakeDay {
  date: string;
  entries: IntakeEntry[];
  totals: IntakeTotals;
  progress: DailyGoalProgress;
}
