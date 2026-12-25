package services.system

import services.tactics.objects.apiTypes.{TacticDraft, TacticProposal}
import services.tactics.objects.{Tactic, TacticId, Formation, FormationPoint, FormationPositionId, FormationSlot, TeamInstructions}
import services.competition.objects.SeasonId
import java.time.{Instant, LocalDate}
import services.matches.objects.*
import services.athlete.objects.{Athlete, AthleteAttributes, AthleteCondition, AthleteId, AthleteProfile, Foot, Position, PositionProficiency}
import services.squad.objects.{BoardAmbition, Coach, CoachAppointment, CoachControl, CoachId, SquadMembership, Team, TeamBoard, TeamId}
import services.career.objects.{CareerId, CareerSetup}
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
  def proposalFor(t: Tactic): TacticProposal =
    val draft = TacticDraft(t.formation, t.instructions, t.entries)
    if t.version == 1 then TacticProposal.Create(t.id, draft)
    else TacticProposal.Revise(t.id, t.version - 1, draft)

  val slots = positions.zipWithIndex.map { (position, index) =>
    val point = FormationPoint(5 + index * 8, 20 + (index % 4) * 20)
    FormationSlot(FormationPositionId.from(s"s$index").toOption.get, position, point)
  }
  val tactic = Tactic(tacticId, 1, Formation(slots), TeamInstructions.default)
  val a = selection(homeRoster)
  val b = selection(awayRoster)
  val revised = tactic.copy(version = 2, instructions = tactic.instructions.copy(defenseWidth = 0.85))
  val substitute = homeRoster.last.id
  val awayBench = awayRoster.last.id
  val awayOff = awayRoster(10).id

  private[system] def roster(team: TeamId): Vector[Athlete] =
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
    MatchSelection(tacticId, 1, Lineup(roster.take(11).zipWithIndex.map((player, index) => LineupAssignment(slots(index).id, player.id)),
      Vector(roster.last.id)))
