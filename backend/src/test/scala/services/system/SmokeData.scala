package services.system

import java.time.{Instant, LocalDate}
import services.matches.objects.*
import services.squad.objects.{Athlete, AthleteAttributes, AthleteCondition, AthleteId, AthleteProfile, BoardAmbition, Coach, CoachAppointment, CoachControl, CoachId, Foot, Position, PositionProficiency, SquadMembership, Team, TeamBoard, TeamId}
import services.career.objects.{CareerId, CareerSetup, SeasonId}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}

private[services] object SmokeData:
  val home = TeamId("home")
  val away = TeamId("away")
  val coach = CoachId("coach")
  val world = CareerId("smoke")
  val season = SeasonId("season")
  val fixture = MatchId("fixture")
  val start = Instant.parse("2026-08-01T09:00:00Z")
  val kickoff = start.plusSeconds(7200)
  val tacticId = TacticId("wide")
  val positions = Vector(Position.Goalkeeper) ++ Vector.fill(4)(Position.CentreBack) ++
    Vector.fill(3)(Position.CentralMidfield) ++ Vector.fill(3)(Position.Striker)
  def write(update: WorldUpdate, operation: String): WorldWrite = WorldWrite(world, update.revision, operation)
  val homeRoster = roster(home).zipWithIndex.map {
    case (player, 5) => player.copy(attributes = player.attributes.copy(technicalShortPass = .85f), condition = AthleteCondition(60, None))
    case (player, 6) => player.copy(attributes = player.attributes.copy(technicalShortPass = .84f))
    case (player, _) => player
  }
  val awayRoster = roster(away)
  val athletes = homeRoster ++ awayRoster
  val board = TeamBoard("Chairperson", BoardAmbition.AvoidRelegation)
  val setup = CareerSetup(start, 91, athletes, Vector(Team(home, "Home", Some(board)), Team(away, "Away")),
    Vector(Coach(coach, "Coach")),
    athletes.map(a => SquadMembership(a.id, if homeRoster.contains(a) then home else away, start, None)),
    Vector(CoachAppointment(coach, home, start, None, CoachControl.Player)))
  val slots = positions.zipWithIndex.map { (position, index) =>
    val point = PitchPoint(5 + index * 8, 20 + (index % 4) * 20)
    FormationSlot(s"s$index", position, point, point)
  }
  val tactic = Tactic(tacticId, 1, Formation(slots),
    TeamInstructions(PossessionInstructions(PassingStyle.Short, ProgressionFocus.Right),
      DefensiveInstructions(DefensiveBlock.Mid, PressingTrigger.WideReception),
      TransitionInstructions(OnRegain.Counter, OnLoss.Regroup)),
    Vector(PositionInstruction("s10", InPossessionRole.Overlap, OutOfPossessionRole.Cover)))
  val a = selection(homeRoster)
  val b = selection(awayRoster)
  val revised = tactic.copy(version = 2, instructions = tactic.instructions.copy(
    mentality = Some(Mentality.Attacking), width = Some(TeamWidth.Wide), adaptToScore = Some(true)))
  val substitute = homeRoster.last.id
  val awayBench = awayRoster.last.id
  val awayOff = awayRoster(10).id

  private def roster(team: TeamId): Vector[Athlete] =
    (0 to 11).map { index =>
      val position = positions(index.min(10))
      Athlete(AthleteId(s"${team.value}-$index"), AthleteProfile(s"Player $index", Some(LocalDate.of(2000, 1, 1)),
        Some(Foot.Right), Vector(PositionProficiency(position, 90)), Set.empty), AthleteAttributes(
          .75f, .75f, .75f, .75f, .75f, .75f, .75f,
          .75f, .75f, .75f, .75f, .75f, .75f, .75f, .75f, .75f,
          .75f, .75f, .75f, .75f, .75f, .75f),
        AthleteCondition(80, None))
    }.toVector

  private def selection(roster: Vector[Athlete]): MatchSelection =
    MatchSelection(tacticId, 1, Lineup(roster.take(11).zipWithIndex.map((player, index) => LineupAssignment(s"s$index", player.id)),
      Vector(roster.last.id)))
