import { GetConditionHistoryApi } from '@/apis/athlete/GetConditionHistoryApi'
import { GetPlayerAppearanceHistoryApi } from '@/apis/matches/GetPlayerAppearanceHistoryApi'
import { GetAthleteClubHistoryApi } from '@/apis/squad/GetAthleteClubHistoryApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { read, useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { dateTime } from '@/ui/career/date'
import { teamName } from '@/ui/career/matches'
import { appearanceLabel, duration, rotationWindow } from '../functions/rotation'

export function RotationDetails({ id, days }: { id: string; days: number }) {
  const { at, team } = useCareer()
  const input = { ...read(at), ids: [id], ...rotationWindow(at.instant, days) }
  const query = useQuery(JSON.stringify([team, input]), () => Promise.all([
    new GetPlayerAppearanceHistoryApi({ ...input, teamId: team }).send(),
    new GetConditionHistoryApi(input).send(),
    new GetAthleteClubHistoryApi(input).send(),
    new GetTeamsApi(read(at)).send(),
  ]))
  return (
    <div className="rounded-xl bg-inset p-4">
      <QueryView query={query}>{([games, samples, periods, teams]) => (
        <div className="grid gap-5 md:grid-cols-2">
          <div>
            <h4 className="mb-2 font-semibold">逐场出场</h4>
            {!games.length && <p className="text-xs text-muted">这段时间没有已结束的比赛。</p>}
            {[...games].reverse().map(game => {
              const player = game.players?.find(p => p.athleteId === id)
              return (
                <div key={game.matchId} className="mb-2 text-xs leading-5">
                  <p className="text-muted">{dateTime(game.kickoff)} · 对阵 {teamName(teams, game.opponent)}</p>
                  <p>{appearanceLabel(game, id)}</p>
                  {player && player.enteredMs !== null && player.leftMs !== null &&
                    <p className="text-muted">在场区间 {duration(player.enteredMs)} – {duration(player.leftMs)}</p>}
                </div>
              )
            })}
          </div>
          <div className="space-y-3">
            <h4 className="font-semibold">生涯体能与伤停</h4>
            <ul className="space-y-1 text-xs leading-5">
              {[...samples].reverse().map(s => (
                <li key={s.revision}>
                  <span className="text-muted">{Date.parse(s.instant) < Date.parse(input.from) ? '期初依据 · ' : ''}
                    {dateTime(s.instant)} · 版本 {s.revision}</span>
                  <p>体能 {s.condition.fitness} · {s.condition.unavailableUntil
                    ? '记录的恢复时刻 ' + dateTime(s.condition.unavailableUntil) : '无伤停记录'}</p>
                </li>
              ))}
            </ul>
            <h4 className="font-semibold">期间效力球队</h4>
            {periods.map(p => (
              <p key={p.teamId + p.startsAt} className="text-xs leading-5">
                {teamName(teams, p.teamId)} · {dateTime(p.startsAt)} 至 {p.endsAt ? dateTime(p.endsAt) : '今'}
              </p>
            ))}
          </div>
        </div>
      )}</QueryView>
    </div>
  )
}
