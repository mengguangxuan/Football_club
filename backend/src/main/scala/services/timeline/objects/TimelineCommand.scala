package services.timeline.objects

/** Stable keys for the versioned write protocol, never supplied by HTTP clients. */
enum TimelineCommand:
  case ScheduleMatch, AddSeason, ScheduleTraining, TalkToPlayer, RecordConversation
  case CreateCareer, AppointCoach, TransferAthlete, AdvanceWorld, SaveTactic, ResolveMatchSummary, StartMatch, ChangeMatchPlan, AdvanceMatch
  case RequestBudget, NegotiateTransfer, ExpandMarket
