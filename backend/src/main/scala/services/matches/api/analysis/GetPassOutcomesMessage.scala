package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.squad.objects.AthleteId
import services.matches.objects.*
import services.matches.utils.RecordedMatch

final case class GetPassOutcomesMessage(worldId: CareerId, matchId: MatchId, athleteId: Option[AthleteId] = None) extends MatchQuery[Vector[PassOutcome]]:
  override protected def summaryOnly: Vector[PassOutcome] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[PassOutcome]] =
    IO.delay(recording.outcomes.filter(o => athleteId.forall(_ == o.pass.fact.touch.by)))

object GetPassOutcomesMessage:
  given Encoder[GetPassOutcomesMessage] = deriveEncoder
  given Decoder[GetPassOutcomesMessage] = deriveDecoder
