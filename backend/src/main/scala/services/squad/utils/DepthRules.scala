package services.squad.utils

import services.athlete.objects.{AthleteId, Position}
import services.athlete.objects.apiTypes.PositionSuitability
import services.matches.objects.LineupAssignment
import services.squad.objects.apiTypes.{SlotDepth, SquadDepth}
import services.tactics.objects.Formation

private[squad] object DepthRules:
  def assign(formation: Formation, assessments: Vector[PositionSuitability],
             locked: Vector[LineupAssignment]): SquadDepth =
    val fixed = locked.map(p => p.slotId -> p.athleteId).toMap
    val taken = fixed.values.toSet
    val eligible = assessments.filter(_.score.exists(_ > 0))
    val candidates = eligible.groupBy(_.position).view.mapValues { rows =>
      rows.sortBy(r => (-r.score.getOrElse(0), r.athleteId.value)).map(_.athleteId)
    }.toMap
    val open = formation.slots.filterNot(s => fixed.contains(s.id))
    val players = eligible.filterNot(r => taken(r.athleteId)).groupBy(_.athleteId)
      .toVector.sortBy(_._1.value).map { (id, rows) =>
        id -> rows.map(r => r.position -> r.score.getOrElse(0)).toMap
      }
    val picks = fixed ++ best(open.map(_.position), players).map((i, id) => open(i).id -> id)
    val slots = formation.slots.map(s =>
      SlotDepth(s.id, s.position, candidates.getOrElse(s.position, Vector.empty), picks.get(s.id)))
    val gaps = slots.collect { case s if !s.assigned.exists(s.candidates.contains) => s.slotId }
    SquadDepth(slots, slots.size - gaps.size, gaps, assessments)

  // At most 11 slots. Each bit represents one filled slot, independent of the player's position label.
  // Descending masks ensure a player cannot be assigned twice during their turn.
  private def best(roles: Vector[Position], players: Vector[(AthleteId, Map[Position, Int])]): List[(Int, AthleteId)] =
    val size = 1 << roles.size
    val scores = Array.fill(size)(-1)
    val picks = Array.fill(size)(List.empty[(Int, AthleteId)])
    scores(0) = 0
    players.foreach { (id, fit) =>
      val options = roles.indices.flatMap(i => fit.get(roles(i)).map(i -> _))
      for mask <- (size - 1) to 0 by -1 if scores(mask) >= 0 do
        options.foreach { (slot, value) =>
          val next = mask | (1 << slot)
          val score = scores(mask) + value
          if next != mask && score > scores(next) then
            scores(next) = score
            picks(next) = (slot -> id) :: picks(mask)
        }
    }
    val winner = scores.indices.filter(scores(_) >= 0).maxBy(mask => (Integer.bitCount(mask), scores(mask)))
    picks(winner)
