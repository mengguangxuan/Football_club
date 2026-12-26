package services.matches.utils.grf

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.{AthleteAttributes, AthleteId}
import services.matches.objects.{MatchId, MatchPlan}
import services.matches.objects.apiTypes.PracticeReplay
import services.matches.utils.grf.protocol.{GrfDirectives, GrfRequest}
import services.squad.objects.TeamId
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.timeline.objects.ReadAt

private[matches] object GrfPractice:
  def run(at: ReadAt, team: MatchPlan, frozen: Map[AthleteId, AthleteAttributes],
      scene: Scene, setup: RehearsalSetup): PracticeReplay =
    val ids = GrfRequestBuilder.roster(team)
    val shape = GrfRequestBuilder.formation(team)
    val empty = GrfDirectives(Vector.empty,Vector.empty)
    val directives = if setup.useDirectives then GrfDirectives.compile(team.tactic,ids,frozen) else empty
    val ours = GrfRequest.Team(team.teamId, ids, shape, team.tactic.instructions, ids.map(frozen), directives)
    // Training opposition has matching abilities and base roles, without our coach's instructions.
    val rivals = ours.copy(team = TeamId("practice-opposition"), tactics = TeamInstructions.default, directives = empty)
    val start = GrfRequest.Start(GrfRequest.protocolVersion, at.worldId, MatchId("practice"),
      setup.seed, Vector(ours, rivals), statistics = false)
    val (side, slot, transition) = scene.possession match
      case PossessionCase.Ours(phase, OwnHolder.Player(id)) => (0, ids.indexOf(id), phase.contains(AttackPhase.Transition))
      case PossessionCase.Theirs(phase, Some(true)) => (1, setup.opponentHolder.get, phase.contains(DefencePhase.Transition))
      case _ => throw new IllegalArgumentException("Missing practice holder")
    val difference = scene.score match
      case Some(ScoreState.Leading) => 1
      case Some(ScoreState.Trailing) => -1
      case _ => 0
    val request = Json.obj("start" -> start.asJson, "spots" -> Vector(setup.players, setup.opponents).asJson,
      "owner" -> side.asJson, "holder" -> slot.asJson, "age" -> (if transition then 0 else 300).asJson,
      "difference" -> difference.asJson)
    val replay = GrfClient.run[PracticeReplay]("grf_rehearsal.py", request,
      sys.env.get("FOOTBALL_GRF_REHEARSAL_PYTHON").filter(_.nonEmpty))
    val frames = replay.frames
    require(frames.size >= 2 && frames.size <= 82 && frames.head.ms == 0 && frames.last.ms <= 8100)
    require(frames.zip(frames.tail).forall((a,b) => a.ms < b.ms))
    require(frames.forall(f => f.players.size == 11 && f.opponents.size == 11 &&
      ((f.owner == -1 && f.holder == -1) || (f.owner >= 0 && f.owner <= 1 && f.holder >= 0 && f.holder < 11))))
    val first = frames.head
    require(first.owner == side && first.holder == slot)
    require((first.players ++ first.opponents).zip(setup.players ++ setup.opponents).forall { (p,s) =>
      math.abs(p.x - s.point.x) < .01 && math.abs(p.y - s.point.y) < .01
    }, "GRF did not preserve starting positions")
    require(replay.decisions.forall(d => d.ms >= 0 && d.ms <= frames.last.ms && d.player >= 0 && d.player < 11))
    replay
