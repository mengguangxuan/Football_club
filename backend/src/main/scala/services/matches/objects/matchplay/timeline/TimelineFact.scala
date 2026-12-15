package services.matches.objects

// Only replay needs the full union. Individual facts have no dependency on it.
type TimelineFact =
  BallContact | RefereeDecision | Goal | RestartTaken | Recovery |
  PlanApplied | Substitution | HalfTime.type | FullTime.type |
  // Historical records retained for existing saves.
  Pressure | Progression | Stop | Carry | Kickoff
