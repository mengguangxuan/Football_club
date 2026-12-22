package services.matches.objects.apiTypes

import services.matches.objects.{LineupStatus, MatchId}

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
  private[matches] def playingTime: PlayingTime = PlayingTime(athleteId, started, enteredMs.map(_ => playedMs))
  def playedSeconds: Int = playedMs / 1000

object Player:
  given Encoder[Player] = deriveEncoder
  given Decoder[Player] = deriveDecoder
