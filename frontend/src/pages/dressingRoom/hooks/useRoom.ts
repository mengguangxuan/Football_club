import { GetTeamMeetingsApi } from '@/apis/dressingroom/GetTeamMeetingsApi'
import { GetPlayerRequestsApi } from '@/apis/dressingroom/GetPlayerRequestsApi'
import { GetCoachesApi } from '@/apis/squad/GetCoachesApi'
import { GetConversationsApi } from '@/apis/dressingroom/GetConversationsApi'
import { GetRelationshipsApi } from '@/apis/dressingroom/GetRelationshipsApi'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { TeamId } from '@/objects/squad/team/TeamId'
import { useCareer, read } from '@/layouts/career'
import { useQuery } from '@/system/api/useQuery'
import { squadAt } from '@/layouts/queries'
async function loadRoom(at: ReadAt, teamId: TeamId) {
  const r = read(at)
  const [{ roster, squad }, conversations, coaches, relationships, meetings, requests] = await Promise.all([
    squadAt(at, teamId),
    new GetConversationsApi({ ...r, teamId }).send(),
    new GetCoachesApi(r).send(),
    new GetRelationshipsApi({ ...r, teamId }).send(),
    new GetTeamMeetingsApi({ ...r, teamId }).send(),
    new GetPlayerRequestsApi({ ...r, teamId }).send(),
  ])
  return { roster, conversations, coaches, relationships, requests, meetings, coach: squad.coach }
}

export type RoomData = Awaited<ReturnType<typeof loadRoom>>
export function useRoom() {
  const { at, team } = useCareer()
  return useQuery(JSON.stringify([at, team]), () => loadRoom(at, team))
}
