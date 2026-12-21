package services.timeline.objects

/** Stable keys for the versioned write protocol, never supplied by HTTP clients. */
enum TimelineCommand:
  case CreateCareer, TransferAthlete, AdvanceWorld, SaveTactic, ResolveMatchSummary
