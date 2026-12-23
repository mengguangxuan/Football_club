import { GetAthleteActionsApi } from '@/apis/timeline/GetAthleteActionsApi'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import { dateTime } from '@/ui/career/date'
import { useState } from 'react'
import { actionLabel } from '@/pages/dressingRoom/functions/labels'
import { QueryView, useQuery } from '@/system/api/useQuery'

export function PlayerActions({
  worldId,
  team,
  revision,
  name,
  personName,
}: {
  worldId: string
  team: string
  revision: number
  name: (id: string) => string
  personName: (p: RelationshipPerson) => string
}) {
  const [publicOnly, setPublicOnly] = useState(false)
  const key = worldId + ':' + team + ':' + revision + ':' + publicOnly

  const query = useQuery(key, () => new GetAthleteActionsApi({ worldId, teamId: team, publicOnly }).send())
  return (
    <div>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-semibold">近期球员行动</h3>
        <div className="flex gap-2" role="group" aria-label="球员行动筛选">
          <button
            type="button"
            className="secondary text-xs aria-pressed:border-accent/50 aria-pressed:text-accent"
            aria-pressed={!publicOnly}
            onClick={() => setPublicOnly(false)}
          >
            全部行动
          </button>
          <button
            type="button"
            className="secondary text-xs aria-pressed:border-accent/50 aria-pressed:text-accent"
            aria-pressed={publicOnly}
            onClick={() => setPublicOnly(true)}
          >
            公开发言
          </button>
        </div>
      </div>
      <QueryView query={query}>
        {(actions) => (
          <>
            {' '}
            {actions.length === 0 && (
              <p className="text-sm text-muted">{publicOnly ? '暂无公开发言。' : '暂无已记录的球员行动。'}</p>
            )}
            <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
              {actions.map(({ athleteId, occurredAt, kind }, index) => (
                <li className="rounded-lg bg-inset px-3 py-2" key={index}>
                  <p>
                    {name(athleteId)} · {actionLabel(kind, name, personName)}
                  </p>
                  {'SpeakPublicly' in kind && (
                    <blockquote className="my-2 whitespace-pre-wrap border-l-2 border-accent/50 pl-2 text-slate-200">
                      {kind.SpeakPublicly.statement.text}
                    </blockquote>
                  )}
                  <time className="text-xs text-muted" dateTime={occurredAt}>
                    {dateTime(occurredAt)}
                  </time>
                </li>
              ))}
            </ul>
          </>
        )}
      </QueryView>{' '}
    </div>
  )
}
