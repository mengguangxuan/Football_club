package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.AthleteAttributes
import services.athlete.objects.apiTypes.RatingImport
import services.athlete.tables.InitialRatingTable.InitialRatingTable
import services.system.api.APIMessage

final case class ImportInitialRatingsMessage(openingId: String, ratings: RatingImport)
    extends APIMessage[Either[String, Unit]]:
  def plan(c: Connection): IO[Either[String, Unit]] =
    val players = ratings.players
    val valid = openingId.nonEmpty && ratings.model.nonEmpty && ratings.statsSeason < ratings.seasonStart &&
      players.nonEmpty && players.map(_.athleteId).distinct.size == players.size && players.forall { p =>
        val hasStats = p.source == RatingImport.Source.MatchStats
        p.athleteId.value.nonEmpty && p.name.trim.nonEmpty && p.position.nonEmpty &&
          p.minutes >= 0 && (p.minutes > 0) == hasStats && p.competition.isDefined == hasStats &&
          p.competition.forall(_ > 0) && AthleteAttributes.valid(p.attributes)
      }
    if !valid then IO.pure(Left("Invalid initial rating snapshot"))
    else InitialRatingTable.insert(c, openingId, ratings).as(Right(()))
