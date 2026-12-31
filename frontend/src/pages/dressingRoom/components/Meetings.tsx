import { useState } from 'react'
import { HoldTeamMeetingApi } from '@/apis/dressingroom/HoldTeamMeetingApi'
import { useCareer } from '@/layouts/career'
import type { RequestReply } from '@/objects/dressingroom/request/RequestReply'
import { dateTime } from '@/ui/career/date'
import { playerName } from '@/ui/career/players'
import type { RoomData } from '../hooks/useRoom'

const labels: Record<RequestReply, string> = {
  Explain: '解释轮换', Decline: '告知暂无位置', Promise: '承诺出场 30 分钟',
}

export function Meetings({ roster, requests, meetings }: Pick<RoomData, 'roster' | 'requests' | 'meetings'>) {
  const { team, busy, run } = useCareer()
  const [open, show] = useState(false)
  const [participant, filter] = useState('')
  const [topic, setTopic] = useState('')
  const [opening, setOpening] = useState('')
  const [participants, invite] = useState<string[]>([])
  const [answers, setAnswers] = useState<Record<string, RequestReply | ''>>({})
  const waiting = requests.filter(r => r.status === 'Waiting' && participants.includes(r.athleteId))
  const ready = participants.length >= 2 && topic.trim() && opening.trim()
  function submit() {
    if (!ready || busy) return
    const decisions: Record<string, RequestReply> = {}
    for (const r of waiting) {
      const reply = answers[r.id]
      if (reply) decisions[r.id] = reply
    }
    void run(send => send(write => new HoldTeamMeetingApi({
      write, teamId: team, topic, opening, participants, decisions,
    })), '已保存会议纪要和个人答复。')
  }

  return (
    <section aria-label="球队会议" className="panel min-w-0 space-y-3 p-5 text-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-bold">球队会议</h2>
        <button className="secondary" aria-expanded={open} onClick={() => show(!open)}>
          {open ? '收起' : '召开会议'}
        </button>
      </div>
      {open && <fieldset disabled={busy} className="min-w-0 space-y-3">
        <input aria-label="议题" placeholder="议题，例如周末轮换" className="w-full rounded-lg bg-inset p-3"
          maxLength={80} value={topic} onChange={e => setTopic(e.target.value)} />
        <textarea aria-label="教练发言" placeholder="向参会球员说明安排，请勿粘贴私聊内容。"
          className="w-full rounded-lg bg-inset p-3" maxLength={600} value={opening}
          onChange={e => setOpening(e.target.value)} />
        <div className="flex items-center justify-between gap-2">
          <span>已邀请 {participants.length} 人 · 至少 2 人</span>
          <button className="text-accent" onClick={() => invite(participants.length === roster.length
            ? [] : roster.map(p => p.id))}>{participants.length === roster.length ? '清空名单' : '邀请全队'}</button>
        </div>
        <div className="grid max-h-44 gap-2 overflow-auto sm:grid-cols-2 lg:grid-cols-3">
          {roster.map(({ id }) => <label className="flex items-center gap-2" key={id}>
            <input type="checkbox" checked={participants.includes(id)} onChange={e =>
              invite(e.target.checked ? [...participants, id] : participants.filter(p => p !== id))} />
            {playerName(roster, id)}
          </label>)}
        </div>
        {waiting.length > 0 && <p className="text-xs text-muted">逐人答复出场诉求，不公开来信原文。承诺将在接下来两场可出场且有详细记录的比赛中核验，至少一场踢满 30 分钟。</p>}
        {waiting.map(r => <label className="flex flex-wrap items-center justify-between gap-2" key={r.id}>
          {playerName(roster, r.athleteId)}
          <select className="rounded-lg bg-inset p-2" value={answers[r.id] ?? ''}
            onChange={e => setAnswers({ ...answers, [r.id]: e.target.value as RequestReply | '' })}>
            <option value="">暂不答复</option>
            {Object.entries(labels).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
          </select>
        </label>)}
        <button className="primary" disabled={!ready || busy} onClick={submit}>确认召开 · 15 分钟</button>
      </fieldset>}
      {!meetings.length && <p className="text-muted">当前任期暂无会议纪要。</p>}
      {meetings.length > 0 && <select aria-label="按参会球员筛选" className="max-w-full rounded-lg bg-inset p-2"
        value={participant} onChange={e => filter(e.target.value)}>
        <option value="">全部会议纪要</option>
        {[...new Set(meetings.flatMap(m => m.responses.map(([id]) => id)))].map(id =>
          <option key={id} value={id}>{playerName(roster, id)}</option>)}
      </select>}
      {meetings.filter(m => !participant || m.responses.some(([id]) => id === participant)).map(m => <details key={m.id} className="break-words rounded-lg bg-inset p-3">
        <summary className="cursor-pointer">{m.topic} · {m.responses.length} 人 · {dateTime(m.startedAt)}</summary>
        <p className="my-3 whitespace-pre-wrap">教练 · {m.opening}</p>
        {m.responses.map(([id, text]) => {
          const request = requests.find(r => r.athleteId === id && m.decisions[r.id])
          return <p key={id} className="mt-1">
            <strong>{playerName(roster, id)}</strong> · {text}
            {request && <span className="ml-2 text-accent">
              {labels[m.decisions[request.id]]}
              {request.status === 'Promised' && ' · 待兑现'}
              {request.status === 'Fulfilled' && ' · 已兑现'}
              {request.status === 'Broken' && ' · 已失约'}
              {request.status === 'Cancelled' && ' · 已终止'}
            </span>}
          </p>
        })}
      </details>)}
    </section>
  )
}
