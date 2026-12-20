package services.matches.objects

// Only replay needs the full union. Individual facts have no dependency on it.
type TimelineFact =
  BallContact | Foul | AdvantagePlayed | CardShown | Goal | RestartTaken | Recovery |
  PlanApplied | Substitution | HalfTime.type | FullTime.type
