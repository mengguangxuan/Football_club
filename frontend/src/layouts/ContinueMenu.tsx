import { useRef } from 'react'
import { GetTeamFixturesApi } from '@/apis/matches/GetTeamFixturesApi'
import { matchPath } from '@/navigation'
import { useQuery } from '@/system/api/useQuery'
import { played } from '@/ui/career/matches'
import { read, useCareer } from './career'
import { advanceCalendar } from './advanceCalendar'
import type { CalendarChoice } from './calendarTarget'

const options = [
  ['hour', '推进 1 小时'],
  ['afternoon', '到下午 14:00'],
  ['tomorrow', '到明早 08:00'],
  ['event', '下一项重要事件'],
  ['match', '下一场比赛'],
] as const

export function ContinueMenu() {
  const { at, team, busy, run } = useCareer()
  const dialog = useRef<HTMLDialogElement>(null)
  const kickoff = useQuery(JSON.stringify([at.worldId, team, at.instant]), async () => {
    const games = await new GetTeamFixturesApi({
      ...read(at), teamId: team, from: at.instant, until: new Date(Date.parse(at.instant) + 1).toISOString(),
    }).send()
    return games.find(game => !played(game))?.id
  })
  if (kickoff.state.status === 'ready' && kickoff.state.data)
    return <a className="primary" href={matchPath(kickoff.state.data)}>开球时间 · 进入比赛中心</a>
  function choose(choice: CalendarChoice) {
    dialog.current?.close()
    void run(send => advanceCalendar(at, team, choice, send), '日历已更新。')
  }
  return <>
    <button className="primary" disabled={busy} onClick={() => dialog.current?.showModal()}>继续</button>
    <dialog ref={dialog} aria-labelledby="calendar-title"
      className="panel m-auto w-[min(90vw,22rem)] p-5 text-slate-100 backdrop:bg-black/60">
      <h2 id="calendar-title" className="text-lg font-bold">推进日历</h2>
      <p className="my-3 text-sm text-muted">按上海时间推进。遇到训练结束或本队开球会先停下。已过下午两点时，下午选项会推进到明天。</p>
      <div className="grid gap-2">
        {options.map(([key, label]) => <button className="secondary" key={key} disabled={busy}
          onClick={() => choose(key)}>{label}</button>)}
        <button className="py-2 text-sm text-muted hover:text-white" onClick={() => dialog.current?.close()}>取消</button>
      </div>
    </dialog>
  </>
}
