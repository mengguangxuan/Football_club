import type { Tactic } from '../Tactic'

export type TacticDraft = Omit<Tactic, 'id' | 'version'>
export type TacticProposal =
  | { Create: { id: string; draft: TacticDraft } }
  | { Revise: { id: string; baseVersion: number; draft: TacticDraft } }
