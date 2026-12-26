package services.tactics.utils

import cats.data.NonEmptyVector
import cats.syntax.all.*
import io.circe.{Decoder, Json}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.syntax.*
import scala.annotation.tailrec
import services.athlete.objects.{AthleteId, Attribute, Rating}
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*

/** The shared AI gateway accepts closed objects and homogeneous arrays.
  * Convert that transport subset to the normal domain unions before exposing a proposal. */
private[tactics] object TranslationWire:
  private def record(fields: (String, Json)*): Json = Json.obj(
    "type" -> "object".asJson, "additionalProperties" -> false.asJson,
    "properties" -> Json.obj(fields*), "required" -> fields.map(_._1).asJson)
  private def array(item: Json) = Json.obj("type" -> "array".asJson, "items" -> item)
  private def scalar(t: String) = Json.obj("type" -> t.asJson)
  private def choices(values: String*) = Json.obj("type" -> "string".asJson, "enum" -> values.asJson)
  private val text = scalar("string")
  private val number = scalar("number")
  private val kinds = Vector("Everyone","Players","FormationPositions","Positions")
  private def scope(options: Vector[String]) =
    record("kind" -> choices(options*), "values" -> array(text))
  private val target = scope(kinds)
  private val minima = record("attribute" -> choices(Attribute.values.map(_.productPrefix).toSeq*), "minimum" -> number)
  private val caps = TacticCatalog.capabilities
  private val phases = (caps.attackPhases.map(_.productPrefix) ++ caps.defencePhases.map(_.productPrefix)).distinct
  val schema: Json = record("items" -> array(record(
    "source" -> text,
    "status" -> choices("Proposed","NeedsClarification","Unsupported"),
    "name" -> text, "explanation" -> text, "question" -> text, "requirements" -> array(text),
    "rules" -> array(record("target" -> target, "action" -> choices(TacticCatalog.names*),
      "tendency" -> choices(caps.tendencies.map(_.productPrefix)*),
      "score" -> choices(("Any" +: caps.scores.map(_.productPrefix))*),
      "phase" -> choices(("Any" +: phases)*), "side" -> choices(("Any" +: caps.sides.map(_.productPrefix))*),
      "within" -> number, "carrier" -> scope(kinds :+ "None"), "minimums" -> array(minima))),
    "limits" -> array(record("group" -> target, "kind" -> choices(caps.runKinds.map(_.productPrefix)*),
      "maximum" -> scalar("integer"))))))

  private case class Scope(kind: String, values: Vector[String]):
    def target: Either[String, Target] =
      val fields = kind match
        case "Everyone" => Json.obj()
        case "Positions" => Json.obj("kinds" -> values.asJson)
        case _ => Json.obj("ids" -> values.asJson)
      Either.cond(kind != "Everyone" || values.isEmpty, (), "Everyone 的 values 必须为空")
        .flatMap(_ => Json.obj(kind -> fields).as[Target].leftMap(_.message))

  private case class Minimum(attribute: Attribute, minimum: Rating)
  private case class Preference(target: Scope, action: String, tendency: Tendency, score: String,
      phase: String, side: String, within: Double, carrier: Scope, minimums: Vector[Minimum]):
    def rule: Either[String, Rule] =
      for
        who <- target.target
        state <- Option.unless(score == "Any")(score).traverse(ScoreState.fromString)
        relative <- Option.unless(side == "Any")(side).traverse(RelativeSide.fromString)
        radius <- Option.unless(within == -1)(within).traverse(Metres.from)
        filter = OffBallFilter(relative, radius)
        _ <- Either.cond(carrier.kind != "None" || (carrier.values.isEmpty && minimums.isEmpty), (),
          "carrier 为 None 时 values 和 minimums 必须为空")
        _ <- Either.cond(minimums.distinctBy(_.attribute).size == minimums.size, (), "minimums 不得重复指定同一属性")
        holder <- Option.unless(carrier.kind == "None")(carrier).traverse(_.target)
        requested = Option.unless(phase == "Any")(phase)
        instruction <- TacticCatalog.byName.get(action) match
          case Some(defence: DefenceAction) =>
            for
              _ <- Either.cond(holder.isEmpty, (), s"$action 不能指定持球队友，carrier 必须为 None")
              p <- requested.traverse(DefencePhase.fromString)
            yield Instruction.Defend(defence, DefenceWhen(p, filter))
          case Some(ball: BallAction) =>
            for
              _ <- Either.cond(holder.isEmpty && filter == OffBallFilter(), (),
                s"$action 只支持 phase 和 score，不能指定接球人、距离或强弱侧")
              p <- requested.traverse(AttackPhase.fromString)
            yield Instruction.WithBall(ball, p)
          case Some(support: SupportAction) =>
            val teammate = holder.map(t => CarrierFilter(t, minimums.map(m => m.attribute -> m.minimum).toMap))
            requested.traverse(AttackPhase.fromString).map(p => Instruction.Support(support, SupportWhen(p, filter, teammate)))
          case None => Left("未知动作，请核对 capabilities")
      yield Rule(who, instruction, tendency, state)

  private case class Cap(group: Scope, kind: RunKind, maximum: PlayerCount)
  private case class Output(status: String, name: String, explanation: String,
      question: String, requirements: Vector[String], rules: Vector[Preference], limits: Vector[Cap])
  private given Decoder[Scope] = deriveDecoder
  private given Decoder[Minimum] = deriveDecoder
  private given Decoder[Preference] = deriveDecoder
  private given Decoder[Cap] = deriveDecoder
  private given Decoder[Output] = deriveDecoder

  private def parse(json: Json, formation: Formation, allowed: Set[AthleteId], original: String): Either[String, Translation] =
    json.as[Output].leftMap(_.getMessage).flatMap { out =>
      val empty = out.rules.isEmpty && out.limits.isEmpty
      val withoutProposal = empty && out.name.isBlank && out.explanation.isBlank
      out.status match
        case "NeedsClarification" if withoutProposal && !out.question.isBlank && out.requirements.isEmpty =>
          Right(Translation.NeedsClarification(out.question))
        case "Unsupported" if withoutProposal && out.question.isBlank && out.requirements.forall(!_.isBlank) =>
          NonEmptyVector.fromVector(out.requirements).toRight("requirements 必须说明无法表达的要求").map(Translation.Unsupported.apply)
        case "Proposed" if !empty && out.question.isBlank && out.requirements.isEmpty &&
            !out.name.isBlank && !out.explanation.isBlank =>
          for
            rules <- out.rules.zipWithIndex.traverse((r, i) => r.rule.leftMap(e => s"rules[$i] $e"))
            limits <- out.limits.zipWithIndex.traverse((l, i) =>
              l.group.target.map(RunLimit(_,l.kind,l.maximum)).leftMap(e => s"limits[$i] $e"))
            id <- CoachTacticId.from("preview")
            entry = CoachTactic(id, out.name, original, rules, limits)
            tactic = Tactic(TacticId("preview"), 1, formation, TeamInstructions.default, Vector(entry))
            _ <- Either.cond(TacticRules.playerIds(tactic.entries).subsetOf(allowed), (), "未知球员 ID，请核对 roster")
            _ <- TacticRules.validate(tactic, None).leftMap(_.toString)
          yield Translation.Proposed(out.name, out.explanation, rules, limits)
        case _ => Left("Proposed 只填 name、explanation 和 rules 或 limits，NeedsClarification 只填 question，Unsupported 只填 requirements")
    }

  final case class Checked(source: String, result: Either[String, Translation]):
    def item: TranslationItem =
      def content(c: Char): Boolean = !c.isWhitespace && !"，,、；;".contains(c)
      val text = source.slice(source.indexWhere(content), source.lastIndexWhere(content) + 1)
      TranslationItem(text, result.getOrElse(Translation.Unverified))
    def feedback: Option[Json] = result match
      case Left(error) => Some(Json.obj("source" -> source.asJson, "error" -> error.take(300).asJson))
      case Right(Translation.Unsupported(_)) =>
        // Do not prime a fresh review with the model's own possibly false claim.
        Some(Json.obj("source" -> source.asJson, "recheck" -> true.asJson))
      case _ => None

  // Only whitespace and punctuation between quotations may be absent. Do not accept
  // paraphrases, missing conditions or the same quotation assigned to two entries.
  private def skipSeparators(text: String): String =
    text.dropWhile(c => c.isWhitespace || "，,。；;！？!?、".contains(c))

  private val coverage = "source 必须按原文顺序连续摘录，覆盖全部要求，不能改写、重复或遗漏条件"

  // Consume exactly one original group, never borrowing text from its neighbours.
  private def group(rows: Vector[Json], formation: Formation, allowed: Set[AthleteId],
      original: String): Either[String, (NonEmptyVector[Checked], Vector[Json])] =
    @tailrec
    def consume(rest: String, pending: Vector[Json],
        acc: Vector[Checked]): Either[String, (NonEmptyVector[Checked], Vector[Json])] =
      if skipSeparators(rest).isEmpty then NonEmptyVector.fromVector(acc).toRight(coverage).map(_ -> pending)
      else pending.headOption.flatMap(_.hcursor.get[String]("source").toOption).map(_.trim) match
        case Some(quote) if skipSeparators(quote).nonEmpty =>
          val next = if rest.startsWith(quote) then rest else skipSeparators(rest)
          if !next.startsWith(quote) then Left(coverage)
          else
            val item = Checked(quote, parse(pending.head, formation, allowed, quote))
            consume(next.drop(quote.length), pending.tail, acc :+ item)
        case _ => Left(coverage)
    consume(original.trim, rows, Vector.empty)

  def read(json: Json, formation: Formation, allowed: Set[AthleteId],
      original: String): Either[String, NonEmptyVector[Checked]] =
    json.hcursor.get[Vector[Json]]("items").leftMap(_.message)
      .flatMap(group(_, formation, allowed, original))
      .flatMap((items, remaining) => Either.cond(remaining.isEmpty, items, coverage))

  /** Only a refusal can be reconsidered as several independent requests. */
  def merge(first: NonEmptyVector[Checked], json: Json, formation: Formation,
      allowed: Set[AthleteId]): NonEmptyVector[Checked] =
    val rows = json.hcursor.get[Vector[Json]]("items").getOrElse(Vector.empty)
    val merged = first.toVector.foldLeftM((Vector.empty[Checked], rows)) { case ((acc, pending), old) =>
      if old.feedback.isEmpty then Right((acc :+ old, pending))
      else group(pending, formation, allowed, old.source).map { (revised, remaining) =>
        val canSplit = old.result.exists(_.isInstanceOf[Translation.Unsupported])
        val next =
          if revised.length == 1 then acc :+ old.copy(result = revised.head.result.orElse(old.result))
          else if canSplit && revised.forall(_.result.isRight) then acc ++ revised.toVector
          else acc :+ old
        (next, remaining)
      }
    }
    merged.toOption.filter(_._2.isEmpty).flatMap(m => NonEmptyVector.fromVector(m._1)).getOrElse(first)
