package services.matches.objects

import io.circe.{Decoder, Encoder, Json}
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
  given Encoder[Player] = Encoder.instance { player =>
    Json.fromJsonObject(fields.encodeObject(player).add("playedSeconds", Json.fromInt(player.playedSeconds)))
  }
  private val fields = deriveEncoder[Player]
  private val read = deriveDecoder[Player]
  given Decoder[Player] = Decoder.instance { cursor =>
    if cursor.downField("playedMs").succeeded then read(cursor)
    else cursor.get[Int]("playedSeconds").flatMap { seconds =>
      read.decodeJson(cursor.value.mapObject(_.add("playedMs", Json.fromInt(seconds * 1000))))
    }
  }
