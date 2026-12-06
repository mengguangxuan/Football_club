package services.football.utils

import services.football.objects.*

private[football] object TacticalMovement:
  private[football] def distance(a: PitchPoint, b: PitchPoint): Double =
    math.hypot(a.x - b.x, a.y - b.y)

  private[football] def turn(point: PitchPoint): PitchPoint =
    PitchPoint(100 - point.x, 100 - point.y)

  private[football] def point(x: Double, y: Double): PitchPoint =
    PitchPoint(x.max(0).min(100), y.max(0).min(100))

  private[football] def approach(from: PitchPoint, to: PitchPoint, limit: Double): PitchPoint =
    val span = distance(from, to)
    if span <= limit then to
    else point(from.x + (to.x - from.x) * limit / span, from.y + (to.y - from.y) * limit / span)

  private[football] def attacking(base: PitchPoint, role: InPossessionRole, carrier: PitchPoint): PitchPoint =
    role match
      case InPossessionRole.HoldPosition => base
      case InPossessionRole.OfferSupport => approach(base, carrier, 6)
      case InPossessionRole.Overlap => point(base.x + 12, base.y + (if base.y < 50 then -7 else 7))
      case InPossessionRole.RunBehind => point(base.x + 16, base.y)

  private[football] def defensive(base: PitchPoint, block: DefensiveBlock, regrouping: Boolean): PitchPoint =
    val line = block match
      case DefensiveBlock.High => 9
      case DefensiveBlock.Mid => 0
      case DefensiveBlock.Low => -9
    point(base.x + line - (if regrouping then 8 else 0), base.y)

  private[football] def passPreference(style: PassingStyle, from: PitchPoint, to: PitchPoint): Double =
    val length = distance(from, to)
    val advance = to.x - from.x
    style match
      case PassingStyle.Short => -length * 0.76 + advance * 0.06
      case PassingStyle.Mixed => -length * 0.24 + advance * 0.25
      case PassingStyle.Direct => -length * 0.12 + advance * 0.55

  private[football] def focusPreference(focus: ProgressionFocus, point: PitchPoint): Double =
    val target = focus match
      case ProgressionFocus.Balanced => point.y
      case ProgressionFocus.Left => 17.0
      case ProgressionFocus.Centre => 50.0
      case ProgressionFocus.Right => 83.0
      case ProgressionFocus.Flanks => if point.y < 50 then 17.0 else 83.0
    -math.abs(point.y - target) * 0.70

  private[football] def shouldPress(trigger: PressingTrigger, target: PitchPoint): Boolean =
    trigger match
      case PressingTrigger.OnReception => true
      case PressingTrigger.WideReception => target.y <= 33 || target.y >= 67
      case PressingTrigger.HoldShape => false
