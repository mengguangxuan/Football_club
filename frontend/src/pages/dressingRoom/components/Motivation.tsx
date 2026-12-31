import { GetMatchMotivationApi } from '@/apis/dressingroom/GetMatchMotivationApi'
import { GetTeamFixturesApi } from '@/apis/matches/GetTeamFixturesApi'
import { read, useCareer } from '@/layouts/career'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { dateTime } from '@/ui/career/date'
import { playerName } from '@/ui/career/players'

const signed = (n: number) => (n > 0 ? '+' : '') + n

export function Motivation({ roster }: { roster: Athlete[] }) {
  const { at, team } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const q = { ...read(at), teamId: team }
    const games = await new GetTeamFixturesApi({ ...q, from: at.instant,
      until: new Date(Date.parse(at.instant) + 90 * 86400000).toISOString() }).send()
    const game = games.find(g => 'Scheduled' in g.state)
    const rows = await new GetMatchMotivationApi({ ...q, matchId: game?.id, candidates: roster.map(p => p.id) }).send()
    return { game, rows: rows.sort((a, b) => a.total - b.total) }
  })
  return (
    <section className="panel min-w-0 p-5" aria-label="赛前态度">
      <h2 className="font-bold">赛前态度</h2>
      <QueryView query={query}>{({ game, rows }) => <>
        <p className="my-2 text-xs leading-relaxed text-muted">
          {game ? dateTime(game.kickoff) + ' · 赛前预估' : '未来 90 天暂无赛程 · 当前预估'}，暂不影响场上表现。
          近四场首发至少三次加 15，连续两次有机会未上场减 20；第三次仍未回复再减 10。
        </p>
        <div className="max-h-64 overflow-auto">
          <table className="w-full whitespace-nowrap text-right text-sm">
            <thead className="sticky top-0 bg-inset text-muted"><tr>
              {['球员', '首发', '连续未上', '关系', '用人', '未回复', '投入'].map(h =>
                <th key={h} className="p-2 first:text-left">{h}</th>)}
            </tr></thead>
            <tbody>{rows.map(m => <tr key={m.athleteId}>
              <td className="p-2 text-left">{playerName(roster, m.athleteId)}</td>
              {[m.starts, m.missed, signed(m.relationship), signed(m.selection), signed(m.unanswered)].map((v, i) =>
                <td className="p-2" key={i}>{v}</td>)}
              <td className="p-2 font-semibold text-accent">{signed(m.total)}</td>
            </tr>)}</tbody>
          </table>
        </div>
      </>}</QueryView>
    </section>
  )
}
