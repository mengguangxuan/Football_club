import type { Match } from '@/objects/matches/matchplay/Match'
import { StartMatchApi } from '@/apis/matches/StartMatchApi'
import { RecommendLineupApi } from '@/apis/matches/RecommendLineupApi'
import { useCareer, read } from '@/layouts/career'
import { selectionAt, tacticAt } from '@/layouts/queries'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { Pitch } from '@/ui/pitch/Pitch'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { selection, valid } from '../functions/plans'

export function Kickoff({ game }: { game: Match }) {
  const { at, team, draft, busy, run } = useCareer()
  const home = game.home === team
  const opponent = home ? game.away : game.home
  const query = useQuery(JSON.stringify([at, team, game.id]), () =>
    Promise.all([selectionAt(at, team), tacticAt(at, opponent).then(async tactic => ({
      tactic,
      recommendation: await new RecommendLineupApi({
        ...read(at), teamId: opponent, matchId: game.id, tacticId: tactic.id, tacticVersion: tactic.version,
        locked: [], coverVacancies: true,
      }).send(),
    }))]),
  )
  return (
    <QueryView query={query}>
      {([own, other]) => {
        const { lineup } = draft(team, game, own.roster, own.squad.available, own.tactic)
        const auto = other.recommendation.lineup
        const a = selection(own.tactic, lineup),
          b = selection(other.tactic, auto)
        const taken = new Set([...auto.starters.map((p) => p.athleteId), ...auto.substitutes])
        const ok =
          valid(
            own.tactic,
            lineup,
            own.squad.available.filter((id) => !taken.has(id)),
          ) && valid(other.tactic, auto, [...taken])
        return (
          <section className="panel space-y-4 p-5">
            <h3>
              确认首发 · 战术 v{a.tacticVersion} · {lineup.substitutes.length} 名替补
            </h3>
            <Pitch markers={formationMarkers(own.tactic, lineup, own.roster)} />
            <p className="text-sm text-muted">对手已按建议排出 {auto.starters.length} 名首发、{auto.substitutes.length} 名替补。
              {other.recommendation.vacancies.length > 0 && '有 ' + other.recommendation.vacancies.length + ' 个位置缺少本位人选。'}
            </p>
            {!ok && <p role="alert">请检查双方首发、替补和报名资格。</p>}
            <a className="secondary mr-3" href="#/squad">
              调整阵容
            </a>
            <button
              className="primary"
              disabled={!ok || busy}
              onClick={() =>
                run(
                  (send) =>
                    send(
                      (write) =>
                        new StartMatchApi({
                          write,
                          matchId: game.id,
                          home: home ? a : b,
                          away: home ? b : a,
                        }),
                    ),
                  '报名完成',
                )
              }
            >
              确认双方名单
            </button>
          </section>
        )
      }}
    </QueryView>
  )
}
