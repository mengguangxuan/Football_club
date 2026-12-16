package services.matches.utils

private[matches] object MatchFitness:
  def after(fitness: Int, started: Boolean): Int =
    (fitness - (if started then 12 else 7)).max(0)
