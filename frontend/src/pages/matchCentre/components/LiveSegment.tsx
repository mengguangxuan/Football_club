import { GetMatchPlaybackApi } from '@/apis/matches/GetMatchPlaybackApi'
import { useCareer } from '@/layouts/career'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Team } from '@/objects/squad/team/Team'
import { QueryView, useQuery } from '@/system/api/useQuery'
import type { Segment } from '../hooks/useWatch'
import { LivePitch } from './LivePitch'
import { Viewer } from './Viewer'

export interface Props {
  game: Match
  teams: Team[]
  detail: DetailedMatch
  segment: Segment
  watch: (last?: MatchFrame) => void
  stop: () => void
  speed: number
  setSpeed: (value: number) => void
}

export function LiveSegment(props: Props) {
  const { at, busy } = useCareer()
  if (at.revision === props.segment.afterRevision)
    return (
      <div className="panel p-5" role="status">
        {props.segment.last && (
          <LivePitch
            frames={[props.segment.last]}
            ms={props.segment.from}
            detail={props.detail}
            home={props.game.home}
          />
        )}
        {busy ? '正在模拟下一段比赛…' : '等待比赛进度更新'}
        <button className="secondary ml-3" onClick={props.stop}>
          本段结束后停止
        </button>
      </div>
    )
  return <SegmentFrames {...props} />
}

function SegmentFrames(props: Props) {
  const { at } = useCareer()
  const input = {
    worldId: at.worldId,
    matchId: props.game.id,
    afterRevision: props.segment.afterRevision,
    throughRevision: at.revision,
  }
  const query = useQuery(JSON.stringify(input), () => new GetMatchPlaybackApi(input).send())
  return (
    <>
      <QueryView query={query}>
        {(frames) => (frames.length ? <Viewer {...props} frames={frames} /> : <p>本段没有可用画面。</p>)}
      </QueryView>
      {(query.state.status !== 'ready' || !query.state.data.length) && (
        <button className="secondary" onClick={props.stop}>
          返回临场指挥
        </button>
      )}
    </>
  )
}
