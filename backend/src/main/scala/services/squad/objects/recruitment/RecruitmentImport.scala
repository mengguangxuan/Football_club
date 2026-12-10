package services.squad.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.LocalDate
import services.accounts.objects.ClubLeague

final case class RecruitmentPlayer(
  athleteId: AthleteId,
  name: String,
  age: Option[Int],
  position: Option[String],
  shirtNumber: Option[Int]
)

object RecruitmentPlayer:
  given Encoder[RecruitmentPlayer] = deriveEncoder
  given Decoder[RecruitmentPlayer] = deriveDecoder

final case class RecruitmentSquad(league: ClubLeague, teamId: Int, name: String, players: Vector[RecruitmentPlayer])

object RecruitmentSquad:
  given Encoder[RecruitmentSquad] = deriveEncoder
  given Decoder[RecruitmentSquad] = deriveDecoder

final case class RecruitmentImport(seasonStart: Int, observedOn: LocalDate, squads: Vector[RecruitmentSquad])

object RecruitmentImport:
  given Encoder[RecruitmentImport] = deriveEncoder
  given Decoder[RecruitmentImport] = deriveDecoder
