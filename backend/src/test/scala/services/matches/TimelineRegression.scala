package services.matches

import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.matches.utils.BallContacts
import services.squad.objects.{AthleteId, TeamId}

object TimelineRegression:
  def verify(frame: MatchFrame, team: TeamId, athlete: AthleteId): Unit =
    val point = PitchPoint(12, 34)
    val clock = MatchClock(12, 1, Some(4))
    val oldFrame = frame.asJson.mapObject(_.remove("motion").remove("control").remove("phase")
      .remove("engineStep").add("ball", point.asJson))
    assert(oldFrame.as[MatchFrame] == Right(MatchFrame(frame.clock, frame.homePlan, frame.awayPlan,
      BallMotion(point, None, None, None), frame.players)))
    val oldPass = Json.obj("clock" -> clock.asJson, "action" -> Json.obj("Pass" -> Json.obj(
      "teamId" -> team.asJson, "passer" -> athlete.asJson, "target" -> point.asJson)))
    val legacy = oldPass.as[Timed[TimelineFact]].fold(throw _, identity)
    assert(legacy.fact == Pass(Touch(athlete, None, TouchKind.Unverified), None, Some(point)))
    val kick = Touch(athlete, Some(point), TouchKind.IntentionalKick)
    val shot = Shot(kick, None)
    val facts: Vector[TimelineFact] = Vector(Pass(kick, None, None), kick, Clearance(kick), shot, shot,
      Foul(team, Some(athlete), None, Some(point)), AdvantagePlayed(team), CardShown(athlete, CardColor.Yellow),
      RestartTaken(RestartKind.FreeKick, team, None, None), Goal(team, Some(GoalCredit.OwnGoalBy(athlete))))
    val timeline = legacy +: facts.map(fact => Timed(clock, fact, Some(7)))
    assert(timeline.asJson.as[Vector[Timed[TimelineFact]]] == Right(timeline))
    assert(BallContacts.verified(timeline) == Vector.fill(5)(Timed(clock, kick, Some(7))))
    assert(BallContacts.shots(timeline) == Vector.fill(2)(Timed(clock, shot, Some(7))))
    assert(Json.fromString("Invalid").as[TouchKind].isLeft)
    assert(BallControl(None).asJson.as[BallControl] == Right(BallControl(None)))
