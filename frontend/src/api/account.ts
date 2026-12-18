export type HouseholdRole = 'OWNER' | 'MEMBER';

export interface HouseholdSummary {
  id: number;
  name: string;
  timezone: string;
  role: HouseholdRole;
}

export interface Account {
  id: number;
  email: string;
  household: HouseholdSummary | null;
}

export interface HouseholdMember {
  profileId: number;
  email: string;
  role: HouseholdRole;
}

export interface HouseholdDetails extends HouseholdSummary {
  joinId: string | null;
  members: HouseholdMember[];
}
