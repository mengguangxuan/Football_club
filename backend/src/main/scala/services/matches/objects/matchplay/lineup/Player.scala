package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

/** One registered athlete at the current clock of a detailed match. */
final case class Player(
  matchId: MatchId,
  teamId: TeamId,
  athleteId: AthleteId,
  started: Boolean,
  playedMs: Int,
  status: LineupStatus,
  enteredMs: Option[Int] = None,
  leftMs: Option[Int] = None,
  fitness: Option[Double] = None,
  cards: Option[Int] = None
):
  def playedSeconds: Int = playedMs / 1000

object Player:
  given Encoder[Player] = deriveEncoder
  given Decoder[Player] = deriveDecoder
