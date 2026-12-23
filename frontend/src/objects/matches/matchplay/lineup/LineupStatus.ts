export type LineupStatus =
  | { OnField: { slotId: string } }
  | { Substitute: Record<string, never> }
  | { Withdrawn: Record<string, never> }
  | { Dismissed: Record<string, never> }
