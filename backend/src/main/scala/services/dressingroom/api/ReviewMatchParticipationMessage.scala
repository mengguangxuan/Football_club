package services.dressingroom.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerEvent, CareerState}
import services.career.objects.apiTypes.CareerChange
import services.dressingroom.utils.RelationshipRules
import services.matches.objects.{Match, MatchState}
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class ReviewMatchParticipationMessage(before: CareerState, after: CareerState, fixture: Match)
  extends APIMessage[CareerChange]:
  override def plan(connection: Connection): IO[CareerChange] =
    fixture.state match
      case MatchState.Finished(_, _) =>
        Vector(fixture.home, fixture.away).traverse { team =>
          GetSquadAtMessage(after, team, after.at).plan(connection).map(team -> _)
        }.map { squads =>
          val (state, reactions) = RelationshipRules.afterMatch(after, fixture, squads.toMap)
          CareerChange(state, RelationshipRules.changes(before, state) ++ reactions.map(CareerEvent.AthleteActed.apply))
        }
      case _ => IO.pure(CareerChange(after, RelationshipRules.changes(before, after)))
