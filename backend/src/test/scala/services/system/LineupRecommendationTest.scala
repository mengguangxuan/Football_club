package services.system

import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import io.circe.syntax.*
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.{RecommendLineupMessage, StartMatchMessage}
import services.matches.objects.{LineupAssignment, MatchSelection}
import services.matches.objects.apiTypes.LineupRecommendation
import services.squad.api.GetSquadDepthMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.api.SaveTacticMessage
import services.tactics.objects.TacticId
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

object LineupRecommendationTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]) =
      db.runTransaction(message.plan).map(_.fold(e => throw new AssertionError(e), identity))
    val initial = SeasonData.opening
    val absent = homeRoster.slice(5, 7).map(_.id).toSet
    val athletes = initial.setup.athletes.map { p =>
      if absent(p.id) then p.copy(condition = p.condition.copy(unavailableUntil = Some(kickoff))) else p
    }
    val opening = initial.copy(setup = initial.setup.copy(athletes = athletes))
    val one = a.lineup.starters(5)
    val fixed = LineupAssignment(slots(10).id, substitute)
    for
      opened <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, opening))
      saved <- ok(SaveTacticMessage(write(opened, "save"), world.value, home, proposalFor(tactic)))
      base <- ok(ResolveRevisionMessage(world))
      early = RecommendLineupMessage(base, fixture, home, tacticId, 1, Vector.empty)
      depth <- ok(GetSquadDepthMessage(base, home, tactic.formation))
      short <- ok(early)
      cover <- ok(early.copy(coverVacancies = Some(true)))
      _ <- IO {
        assert(depth.covered == 9 && depth.vacancies.size == 2)
        assert(short.lineup.starters.size == 9 && short.vacancies == depth.vacancies)
        assert(cover.lineup.starters.size == 10 && cover.vacancies == depth.vacancies)
        assert(!cover.lineup.athleteIds.exists(absent))
        assert(early.asJson.as[RecommendLineupMessage].contains(early))
        assert(short.asJson.as[LineupRecommendation].contains(short))
      }
      _ <- List(early.copy(locked = Vector(one)), early.copy(locked = Vector(fixed, fixed)),
        early.copy(locked = Vector(fixed, fixed.copy(slotId = slots(8).id))),
        early.copy(teamId = TeamId("club1")), early.copy(tacticVersion = 2),
        early.copy(tacticId = TacticId("opening-away"))).traverse_ { invalid =>
          db.runTransaction(invalid.plan).map(result => assert(result.isLeft))
        }
      reached <- ok(AdvanceWorldMessage(write(saved, "kickoff"), world.value, kickoff))
      now <- ok(ResolveRevisionMessage(world))
      query = early.copy(at = now, locked = Vector(fixed))
      own <- ok(query)
      other = early.copy(at = now, teamId = away, tacticId = TacticId("opening-away"), coverVacancies = Some(true))
      rival <- ok(other)
      before <- ok(ResolveRevisionMessage(world))
      _ <- IO {
        assert(now == before && own.lineup.starters.contains(fixed) && own.vacancies.isEmpty)
        assert(own.lineup.athleteIds.distinct.size == 12 && own.lineup.substitutes.size == 1)
        assert(rival.lineup.starters.size == 11 && rival.lineup.athleteIds.distinct.size == 12)
      }
      _ <- ok(StartMatchMessage(write(reached, "start"), world.value, fixture,
        MatchSelection(tacticId, 1, own.lineup), MatchSelection(other.tacticId, 1, rival.lineup)))
      current <- ok(ResolveRevisionMessage(world))
      closed <- db.runTransaction(query.copy(at = current).plan)
      original <- ok(early)
      _ <- IO(assert(closed.isLeft && original == short))
    yield ()
  }
