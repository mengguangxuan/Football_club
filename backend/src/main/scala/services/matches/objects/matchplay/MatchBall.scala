package services.matches.objects

import services.squad.objects.{AthleteId, TeamId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum MatchBall:
  case Held(athleteId: AthleteId, needsControl: Boolean)
  case Passing(passer: AthleteId, at: PitchPoint, target: PitchPoint)
  case Loose(at: PitchPoint)
  case Kickoff(teamId: TeamId)

object MatchBall:
  given Encoder[MatchBall] = deriveEncoder
  given Decoder[MatchBall] = deriveDecoder
