package services.dressingroom

import cats.effect.IO
import services.dressingroom.utils.RelationshipRules
import java.time.Instant
import services.dressingroom.objects.{AthleteActionKind, PublicStatementChannel, PublicStatementStance, RelationshipPerson}
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.{MatchAppearances, PlayingTime}
import services.athlete.objects.AthleteId
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}

object TacticalRegression:
  def verify: IO[Unit] =
    val home = TeamId("home")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val unused = PlayingTime(athleteId, false, None)
    val extended = (1 to 9).map(i => MatchAppearances(MatchId(s"match-$i"), Vector(unused), at.plusSeconds(i))).toVector
    val matches = extended.take(3)
    def review(games: Vector[MatchAppearances]) = IO {
      val streak = games.reverse.takeWhile(_.players.exists(_.playedMs == 0)).map(_.matchId)
      RelationshipRules.afterMatch(at, appointment, Map(athleteId -> streak)).map(_.kind)
    }
    def entry(ms: Int) = MatchAppearances(MatchId("match-4"), Vector(unused.copy(durationMs = Some(ms))), at.plusSeconds(4))
    for
      second <- review(matches.take(2))
      actions <- review(matches)
      zero <- review(matches :+ entry(0))
      brief <- review(matches :+ entry(1))
      fourth <- review(matches :+ entry(2700000))
      publicActions <- review(extended.take(6))
      ninth <- review(extended)
    yield
      assert(second == Vector(AthleteActionKind.RequestMeeting(coachId)))
      assert(actions == Vector(AthleteActionKind.RaisePlayingTimeConcern(coachId, matches.map(_.matchId))))
      assert(zero.isEmpty && brief.isEmpty && fourth.isEmpty)
      val statement = publicActions.collectFirst { case AthleteActionKind.SpeakPublicly(value) => value }.get
      assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
      assert(statement.matchId.contains(extended(5).matchId) && statement.about.contains(RelationshipPerson.Coach(coachId)))
      assert(ninth == Vector(AthleteActionKind.RequestTransfer(home)))
