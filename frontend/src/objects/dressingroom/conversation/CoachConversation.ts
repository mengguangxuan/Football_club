import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { ConversationSpeaker } from '@/objects/dressingroom/conversation/ConversationSpeaker'

export interface CoachConversation {
  coach: CoachAppointment
  athleteId: AthleteId
  at: string
  playerStatement: string
  coachReply: string
  initiatedBy: ConversationSpeaker | null
  aiGenerated: boolean | null
}
