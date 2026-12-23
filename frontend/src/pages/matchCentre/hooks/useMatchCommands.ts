import { AdvanceMatchApi } from '@/apis/matches/AdvanceMatchApi'
import { ChangeMatchPlanApi } from '@/apis/matches/ChangeMatchPlanApi'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import { useCareer } from '@/layouts/career'
export function useMatchCommands(matchId: string, detail: DetailedMatch | undefined, record: boolean) {
  const { run, team } = useCareer()
  function change(next: MatchSelection) {
    return run(
      (send) => send((write) => new ChangeMatchPlanApi({ write, matchId, teamId: team, selection: next })),
      '比赛方案已提交',
    )
  }
  function advance(targetMs: number, stopAtRestart = false) {
    return run(
      (send) =>
        send(
          (write) =>
            new AdvanceMatchApi({
              write,
              matchId,
              targetMs,
              stopAtRestart,
              recordPlayback: record,
              confirmWindow: detail?.windowId ?? undefined,
            }),
        ),
      '比赛已推进',
    )
  }
  return { change, advance }
}
