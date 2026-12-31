package services.timeline.objects

/** Stable keys for the versioned write protocol, never supplied by HTTP clients. */
enum TimelineCommand:
  case ScheduleMatch, AddSeason, ScheduleTraining, TalkToPlayer, RecordConversation
  case CreateCareer, AppointCoach, TransferAthlete, AdvanceWorld, SaveTactic, ResolveMatchSummary, StartMatch, ChangeMatchPlan, AdvanceMatch
  case RequestBudget, NegotiateTransfer, ExpandMarket, RespondToPlayerRequest, HoldTeamMeeting

  def minutes: Int = this match
    case TalkToPlayer | RespondToPlayerRequest => 3
    case RequestBudget | HoldTeamMeeting => 15
    case NegotiateTransfer => 20
    case _ => 0

  def advancesTime: Boolean = minutes > 0 || this == AdvanceWorld || this == AdvanceMatch
