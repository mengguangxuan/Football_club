import { AdvanceWorldApi } from '../../../apis/career/AdvanceWorldApi'
import { ResolveMatchSummaryApi } from '../../../apis/matches/ResolveMatchSummaryApi'
import type { CareerState } from '../../../apis/career/objects/career'
import type { Transaction } from '../objects/desk'

export async function advanceCalendar(state: CareerState, team: string, target: string, send: Transaction) {
  const scheduled = state.matches
    .filter(match => match.kickoff < target && 'Scheduled' in match.state)
    .sort((a, b) => a.kickoff.localeCompare(b.kickoff))
  if (scheduled.some(match => match.home === team || match.away === team)) {
    throw new Error('请先在比赛中心完成本队比赛。')
  }
  let at = state.at
  for (const match of scheduled) {
    if (at < match.kickoff) {
      await send(write => new AdvanceWorldApi({ write, target: match.kickoff }))
      at = match.kickoff
    }
    await send(write => new ResolveMatchSummaryApi({ write, matchId: match.id }))
  }
  if (at < target) {
    await send(write => new AdvanceWorldApi({ write, target }))
  }
}
