package services.matches

import services.matches.objects.TimelineFactCodec.given

import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object TimelineRegression:
  def verify(frame: MatchFrame, team: TeamId, athlete: AthleteId): Unit =
    val point = PitchPoint(12, 34)
    val clock = MatchClock(724123, 1)
    assert(clock.minute == 12 && clock.second == 4 && clock.millisecond == 123)
    assert(frame.asJson.as[MatchFrame] == Right(frame))
    assert(frame.asJson.asObject.get.keys.toSet == Set("clock", "ball", "ballHeight", "players"))
    val facts: Vector[TimelineFact] = Vector(
      Foul(team, Some(athlete), None, Some(point)), CardShown(athlete, CardColor.Yellow),
      Goal(team, Some(GoalCredit.OwnGoalBy(athlete))), PlanApplied(team, 0),
      Substitution(team, Vector(athlete), Vector.empty), HalfTime, FullTime)
    facts.foreach { fact =>
      assert(fact.asJson.asObject.exists(_.keys.toList == List(fact.productPrefix)))
    }
    val timeline = facts.map(fact => Timed(clock, fact))
    assert(timeline.asJson.as[Vector[Timed[TimelineFact]]] == Right(timeline))
    assert(Json.obj("Carry" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("Unknown" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("Shot" -> Json.Null).as[TimelineFact].isLeft)
    assert(Json.obj("HalfTime" -> Json.obj(), "FullTime" -> Json.obj()).as[TimelineFact].isLeft)
