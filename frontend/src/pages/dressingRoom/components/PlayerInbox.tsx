import { useState } from 'react'
import { RespondToPlayerRequestApi } from '@/apis/dressingroom/RespondToPlayerRequestApi'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { PlayerRequest } from '@/objects/dressingroom/request/PlayerRequest'
import type { RequestReply } from '@/objects/dressingroom/request/RequestReply'
import { useCareer } from '@/layouts/career'
import { matchPath } from '@/navigation'
import { dateTime } from '@/ui/career/date'
import { playerName } from '@/ui/career/players'
import { inbox, resultText } from '../functions/requests'

export function PlayerInbox({ requests, roster }: { requests: PlayerRequest[]; roster: Athlete[] }) {
  const { waiting, promised, history } = inbox(requests)
  const [chosen, choose] = useState('')
  const rows = [...waiting, ...promised, ...history]
  const current = rows.find(r => r.id === chosen) ?? rows[0]
  return (
    <section aria-label="球员来信" className="panel min-w-0 p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-bold">球员来信</h2>
        <span className="text-sm text-accent">{waiting.length} 待回复 · {promised.length} 待兑现</span>
      </div>
      {current ? (
        <div className="mt-3 grid min-w-0 gap-4 md:grid-cols-[minmax(180px,1fr)_2fr]">
          <div className="max-h-52 space-y-1 overflow-auto">
            {rows.map(r => (
              <button key={r.id} type="button" aria-pressed={r.id === current.id}
                className={'block w-full rounded-lg px-3 py-2 text-left text-sm ' +
                  (r.id === current.id ? 'bg-accent-soft text-accent' : 'hover:bg-inset')}
                onClick={() => choose(r.id)}>
                {playerName(roster, r.athleteId)}
                <span className="block text-xs text-muted">{resultText(r)}</span>
              </button>
            ))}
          </div>
          <Letter request={current} name={playerName(roster, current.athleteId)} />
        </div>
      ) : <p className="mt-2 text-sm text-muted">暂无来信。连续两次有机会却未获得出场时间的球员会主动联系你。</p>}
    </section>
  )
}

function Letter({ request: r, name }: { request: PlayerRequest; name: string }) {
  const { team, busy, run } = useCareer()
  function answer(reply: RequestReply) {
    void run(send => send(write => new RespondToPlayerRequestApi({ write, teamId: team, requestId: r.id, reply })),
      reply === 'Promise' ? '已记录出场承诺。' : '已回复球员。')
  }
  return (
    <div className="min-w-0 space-y-3 rounded-xl bg-inset p-4 text-sm">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <strong>{name}</strong><span className="text-xs text-muted">{dateTime(r.openedAt)}</span>
      </div>
      <p>{r.statement}</p>
      <div className="flex flex-wrap gap-2 text-xs text-muted">
        {r.missed.map((id, i) => <a className="underline" href={matchPath(id)} key={id}>未获时间 · 第 {i+1} 场</a>)}
        {r.checked.map((id, i) => <a className="underline" href={matchPath(id)} key={id}>核验 · 第 {i+1} 场</a>)}
      </div>
      {r.reply && <p className="text-accent">教练 · {r.reply}</p>}
      {r.status === 'Waiting' ? <>
        <p className="text-xs leading-relaxed text-muted">回复占用 3 分钟。承诺后，接下来两场可出场且有详细记录的比赛中，至少一场要踢满 30 分钟。</p>
        <div className="flex flex-wrap gap-2">
          <button className="secondary" disabled={busy} onClick={() => answer('Explain')}>解释轮换</button>
          <button className="secondary" disabled={busy} onClick={() => answer('Decline')}>告知暂无位置</button>
          <button className="primary" disabled={busy} onClick={() => answer('Promise')}>承诺出场 30 分钟</button>
        </div>
      </> : <p className="font-semibold">{resultText(r)}</p>}
    </div>
  )
}
