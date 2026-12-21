package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class Goal(teamId: TeamId, credit: Option[GoalCredit])
object Goal:
  given Encoder[Goal] = deriveEncoder
  private val current: Decoder[Goal] = deriveDecoder
  given Decoder[Goal] = Decoder.instance { cursor =>
    if cursor.downField("credit").succeeded then current(cursor)
    else for
      team <- cursor.get[TeamId]("teamId")
      scorer <- cursor.get[Option[AthleteId]]("athleteId")
    yield Goal(team, scorer.map(GoalCredit.ScoredBy.apply))
  }
