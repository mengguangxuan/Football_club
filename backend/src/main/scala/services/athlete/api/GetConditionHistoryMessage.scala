package services.athlete.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.AthleteId
import services.athlete.objects.apiTypes.ConditionSample
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.system.api.APIMessage
import services.timeline.api.GetRevisionTimesMessage
import services.timeline.objects.ReadAt

final case class GetConditionHistoryMessage(at: ReadAt, ids: Set[AthleteId], from: Instant, until: Instant)
    extends APIMessage[Either[CareerError, Vector[ConditionSample]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[ConditionSample]]] =
    if ids.isEmpty || !from.isBefore(until) then IO.pure(Left(CareerError.InvalidInput("请选择球员和有效时段")))
    else for
      rows <- AthleteVersionTable.conditions(c, at, ids)
      clocks <- GetRevisionTimesMessage(at, rows.iterator.map(_._2).toSet).plan(c)
    yield
      val times = clocks.map(t => t.revision -> t.instant).toMap
      if rows.map(_._1).toSet != ids then Left(CareerError.Missing("此版本中找不到所选球员"))
      else if rows.exists(r => !times.contains(r._2)) then Left(CareerError.InvalidState("缺少体能记录对应的版本"))
      else
        val history = rows.groupBy(_._1).valuesIterator.flatMap { changes =>
          val samples = changes.map((id, revision, condition) => ConditionSample(id, revision, times(revision), condition))
          // Include the last observation before the window as a baseline, keeping its actual timestamp.
          val (before, inside) = samples.takeWhile(_.instant.isBefore(until)).span(_.instant.isBefore(from))
          before.takeRight(1) ++ inside
        }
        Right(history.toVector.sortBy(p => (p.revision, p.athleteId.value)))

object GetConditionHistoryMessage:
  given Encoder[GetConditionHistoryMessage] = deriveEncoder
  given Decoder[GetConditionHistoryMessage] = deriveDecoder
