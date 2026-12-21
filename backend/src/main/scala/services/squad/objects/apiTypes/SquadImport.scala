package services.squad.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.LocalDate
import services.accounts.objects.ClubLeague
import services.athlete.objects.AthleteId

final case class SquadImport(seasonStart: Int, observedOn: LocalDate, squads: Vector[SquadImport.ClubRoster])

object SquadImport:
  final case class PlayerRecord(
    athleteId: AthleteId,
    name: String,
    age: Option[Int],
    position: Option[String],
    shirtNumber: Option[Int]
  )

  object PlayerRecord:
    given Encoder[PlayerRecord] = deriveEncoder
    given Decoder[PlayerRecord] = deriveDecoder

  final case class ClubRoster(league: ClubLeague, teamId: Int, name: String, players: Vector[PlayerRecord])

  object ClubRoster:
    given Encoder[ClubRoster] = deriveEncoder
    given Decoder[ClubRoster] = deriveDecoder

  given Encoder[SquadImport] = deriveEncoder
  given Decoder[SquadImport] = deriveDecoder
