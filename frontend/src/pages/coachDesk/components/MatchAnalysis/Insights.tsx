import type { TeamAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import { ratio, territory } from './metrics'

export function Insights({ team, name, shots }: { team?: TeamAnalysis; name: string; shots: boolean }) {
  const f = team?.field
  if (!team || !f) return null
  const routes = [['左路', f.finalThirdLeft], ['中路', f.finalThirdCentre], ['右路', f.finalThirdRight]] as const
  const top = [...routes].sort((a, b) => b[1] - a[1])[0]
  const risk = team.losses?.filter(l => l.shots.length).length
  const p = f.passing
  return <section className="space-y-2">
    <h3 className="font-semibold">{name} · 复盘线索</h3>
    <div className="grid gap-2 text-sm md:grid-cols-3">
      <p className="rounded-xl bg-inset p-3">{territory(f) ? '进攻三区共有 ' + territory(f) + ' 次触球，' + top[0] + '占 ' + ratio(top[1], territory(f)) + '。可对照传球网络检查该侧接应。' : '没有记录到进攻三区触球。'}</p>
      <p className="rounded-xl bg-inset p-3">{p?.located ? '定位到 ' + p.located + ' 次成功传球，其中 ' + p.progressive + ' 次向前推进至少 10 米。可结合各区成功率检查出球难点。' : '缺少可定位的成功传球。'}</p>
      <p className="rounded-xl bg-inset p-3">{shots && risk != null ? '运动战失权 ' + team.losses?.length + ' 次，对手在随后 ' + risk + ' 个回合形成射门。' + (risk ? '可在球队分析中逐次复盘。' : '') : '缺少完整的失权和射门记录。'}</p>
    </div>
  </section>
}
