package services.matches.utils

import services.athlete.objects.Position
import services.matches.objects.{Lineup, LineupAssignment}
import services.matches.objects.apiTypes.LineupRecommendation
import services.squad.objects.apiTypes.SquadDepth

private[matches] object LineupRecommendations:
  def select(depth: SquadDepth, coverVacancies: Boolean): LineupRecommendation =
    val fits = depth.assessments.map(f => (f.athleteId, f.position) -> f).toMap
    val assigned = depth.slots.flatMap(_.assigned).toSet
    val available = depth.assessments.groupBy(_.athleteId)
    val remaining = available.keySet -- assigned
    // Emergency cover can only draw from unused eligible players. It never counts as natural depth.
    val cover = if !coverVacancies then Vector.empty else
      depth.slots.filter(_.assigned.isEmpty).foldLeft(Vector.empty[LineupAssignment]) { (chosen, slot) =>
        val free = remaining -- chosen.map(_.athleteId)
        val best = free.toVector.sortBy { id =>
          val player = fits(id -> slot.position)
          val keeper = fits.get(id -> Position.Goalkeeper).exists(_.score.exists(_ > 0))
          (keeper && slot.position != Position.Goalkeeper, -player.attributes.map(_._2).sum, id.value)
        }.headOption
        chosen ++ best.map(LineupAssignment(slot.slotId, _))
      }
    val starters = depth.slots.flatMap { slot =>
      slot.assigned.map(LineupAssignment(slot.slotId, _)).orElse(cover.find(_.slotId == slot.slotId))
    }
    val positions = depth.slots.map(s => s.slotId -> s.position).toMap
    val reasons = starters.map(s => fits(s.athleteId -> positions(s.slotId)))
    val substitutes = (remaining -- cover.map(_.athleteId)).toVector.sortBy { id =>
      (-available(id).flatMap(_.score).maxOption.getOrElse(0), id.value)
    }
    val (keepers, outfield) = substitutes.partition(id => fits.get(id -> Position.Goalkeeper).exists(_.score.exists(_ > 0)))
    val bench = keepers.take(1) ++ outfield
    LineupRecommendation(Lineup(starters, bench.take(12)), reasons, depth.vacancies)
