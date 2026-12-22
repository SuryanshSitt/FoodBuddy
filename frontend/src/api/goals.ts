import type { MacroTotals } from './recipes';

export interface GoalSet {
  effectiveDate: string;
  targets: MacroTotals;
}

export interface GoalProfile {
  id: number;
  email: string;
  today: string;
  date: string;
  goals: GoalSet | null;
  goalHistory: GoalSet[];
}

export interface NutrientProgress {
  consumed: string;
  target: string | null;
  percentage: string | null;
  remaining: string | null;
  above: string | null;
  status: 'UNSET' | 'REMAINING' | 'MET' | 'EXCEEDED';
}

export interface DailyGoalProgress {
  effectiveDate: string | null;
  protein: NutrientProgress;
  carbohydrate: NutrientProgress;
  fat: NutrientProgress;
}
