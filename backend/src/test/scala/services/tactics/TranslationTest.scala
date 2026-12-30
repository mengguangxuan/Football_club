package services.tactics

import cats.data.NonEmptySet
import cats.effect.{IO, Ref}
import io.circe.{Json, JsonObject}
import io.circe.parser.parse
import io.circe.syntax.*
import services.ai.objects.{AIError, AITask}
import services.athlete.objects.Position
import services.system.SmokeData.*
import services.tactics.api.TranslateCoachTacticMessage
import services.tactics.objects.*
import services.tactics.objects.apiTypes.{Translation, TranslationResult}
import services.tactics.utils.{TacticCatalog, TranslationWire}
import services.timeline.objects.ReadAt

object TranslationTest:
  private val at = ReadAt(world, 1, start)
  private val pair = "B 费多直塞，他持球时库尼亚打身后"
  private val cross = "阵地战边锋多传中"
  private val receiver = "后场断球后优先交给 B 费"
  private val cover = "防守时两名中前卫回撤保护中卫"
  private val unknown = "让他前插"
  private val receive = "中锋回撤接应"
  private val drop = """{"target":{"kind":"Positions","values":["Striker"]},
    "action":"DropDeep","score":"Any","phase":"Any","side":"Any","tendency":"Often",
    "within":-1,"carrier":{"kind":"None","values":[]},"minimums":[]}"""
  private val support = Rule(Target.Positions(NonEmptySet.of(Position.Striker)),
    Instruction.Support(SupportAction.Run(RunKind.DropDeep)), Tendency.Often)
  private val ball = """{"target":{"kind":"Players","values":["home-5"]},
    "action":"ThroughBall","score":"Any","phase":"Any","side":"Any","tendency":"Often",
    "within":-1,"carrier":{"kind":"None","values":[]},"minimums":[]}"""
  private val run = ball.replace("ThroughBall","RunInBehind").replace("home-5","home-6")
    .replace(""""None","values":[]""", """"Players","values":["home-5"]""")
  private val wide = ball.replace("ThroughBall","Cross").replace("Players","Positions")
    .replace("home-5","Winger").replace(""""phase":"Any"""",""""phase":"Settled"""")
  private def row(source: String, rules: String*): Json =
    Json.obj("source" -> source.asJson, "status" -> "Proposed".asJson,
      "name" -> "安排".asJson, "explanation" -> "创造机会".asJson, "question" -> "".asJson,
      "requirements" -> Json.arr(), "rules" -> rules.map(r => parse(r).toOption.get).asJson, "limits" -> Json.arr())
  private def empty(source: String) = row(source).deepMerge(
    Json.obj("name" -> "".asJson, "explanation" -> "".asJson))
  private def unsupported(source: String, reason: String) = empty(source).deepMerge(
    Json.obj("status" -> "Unsupported".asJson, "requirements" -> Json.arr(reason.asJson)))
  private val ask = empty(unknown).deepMerge(
    Json.obj("status" -> "NeedsClarification".asJson, "question" -> "谁前插？".asJson))
  private def answer(items: Json*) = Json.obj("items" -> items.asJson)
  private val good = row(pair, ball, run)
  private val wrong = row(pair, ball, run.replace("home-6","invented"))
  private val validCross = row(cross, wide)
  private val capped = s"$pair，最多一人打身后"
  private def cappedPlay(maximum: Int) = row(capped, ball, run).deepMerge(Json.obj(
    "limits" -> Json.arr(Json.obj("group" -> Json.obj("kind" -> "Everyone".asJson, "values" -> Json.arr()),
      "kind" -> "RunInBehind".asJson, "maximum" -> maximum.asJson))))

  private def catalog(): Unit =
    val guide = TacticCatalog.forCoach.hcursor
    def check(branch: String, expected: Set[String], fields: Set[String]): Unit =
      val group = guide.downField(branch)
      assert(group.get[Set[String]]("conditions").contains(fields))
      assert(group.get[Set[String]]("phases").contains(Set("Any", "Transition", "Settled")))
      val actions = group.get[Map[String, Json]]("actions").toOption.get
      assert(actions.keySet == expected)
      actions.values.foreach { info =>
        for field <- List("meaning", "example", "counterexample") do
          assert(info.hcursor.get[String](field).exists(!_.isBlank))
      }
    val common = Set("phase", "score")
    val offBall = common ++ Set("side", "within")
    check("WithBall", Set("Cross", "SwitchPlay", "Dribble", "ThroughBall"), common)
    check("Support", Set("Overlap", "DropDeep", "RunInBehind", "StayWide"), offBall ++ Set("carrier", "minimums"))
    check("Defend", Set("Press"), offBall)
    val names = TranslationWire.schema.hcursor.downField("properties").downField("items").downField("items")
      .downField("properties").downField("rules").downField("items").downField("properties").downField("action")
      .get[Vector[String]]("enum").toOption.get
    assert(names.size == 9 && names.toSet == TacticCatalog.byName.keySet)
    assert(guide.downField("Support").downField("actions").downField("DropDeep")
      .get[String]("example").exists(_.contains(receive)))

  def verify(): Unit =
    catalog()
    def read(source: String, rows: Json*) = TranslationWire.read(answer(rows*), tactic.formation,
      homeRoster.map(_.id).toSet, source)
    def single(item: Json) = read(pair, item).toOption.get.head.result
    val basic = read(receive, row(receive, drop)).toOption.get.head.result.toOption.get
    assert(basic.asInstanceOf[Translation.Proposed].rules == Vector(support))
    val specific = "阵地进攻时，5 号持球时中锋回撤接应"
    val filtered = parse(drop).toOption.get.deepMerge(Json.obj("phase" -> "Settled".asJson,
      "carrier" -> Json.obj("kind" -> "Players".asJson, "values" -> Vector("home-5").asJson)))
    val withHolder = read(specific, row(specific, filtered.noSpaces)).toOption.get.head.result.toOption.get
    val holder = CarrierFilter(Target.Players(NonEmptySet.of(homeRoster(5).id)))
    assert(withHolder.asInstanceOf[Translation.Proposed].rules.head.instruction ==
      Instruction.Support(SupportAction.Run(RunKind.DropDeep), SupportWhen(Some(AttackPhase.Settled), carrier = Some(holder))))
    assert(single(row(pair, filtered.noSpaces.replace("DropDeep","Press"))).isLeft)
    assert(single(good).exists(_.asInstanceOf[Translation.Proposed].rules.size == 2))
    assert(single(wrong).isLeft) // never accept half a coordinated play
    assert(single(row(pair, ball.replace("-1", "5"))).isLeft)
    assert(single(row(pair, ball.replace("ThroughBall", "Teleport"))).isLeft)
    assert(single(good.deepMerge(Json.obj("status" -> "Unsupported".asJson))).isLeft)
    assert(single(good.deepMerge(Json.obj("question" -> "是否保留条件？".asJson))).isLeft)
    assert(single(unsupported(pair, "不能表达").deepMerge(Json.obj("name" -> "安排".asJson))).isLeft)
    assert(single(unsupported(pair, " ")).isLeft)
    assert(single(row(pair, ball, ball.replace("Often", "Rarely"))).isLeft)
    assert(single(row(pair, ball.replace("Players", "FormationPositions"))).isLeft)
    assert(read(pair).isLeft && read(pair, good, good).isLeft)
    assert(read(s"$pair，$cross", validCross, good).isLeft)
    assert(read(s"$pair，$cross", good).isLeft)
    assert(read("落后时" + cross, validCross).isLeft)
    for separator <- Vector("， ", ", ", "、", "；　", "; ") do
      val original = pair + separator + cross + "。"
      for (left, right) <- Vector((pair + separator, cross), (pair, separator + cross), (pair, cross)) do
        val items = read(original, row(left, ball, run), row(right + "。", wide)).toOption.get
        assert(items.toVector.map(_.item.source) == Vector(pair, cross + "。"))
    assert(read(unknown + "？", unsupported(unknown + "？", "无法表达")).toOption.get.head.item.source == unknown + "？")
    val play = read(capped, cappedPlay(1)).toOption.get.head.result.toOption.get.asInstanceOf[Translation.Proposed]
    assert(play.rules.size == 2 && play.runLimits.map(_.maximum.value) == Vector(1))
    assert(read(capped, cappedPlay(12)).toOption.get.head.result.isLeft)
    assert(read(unknown, ask).toOption.get.head.result.contains(Translation.NeedsClarification("谁前插？")))
    val entry = read(cross, validCross).toOption.get.head.result.toOption.get.asInstanceOf[Translation.Proposed]
    assert(entry.rules.head.instruction == Instruction.WithBall(BallAction.Cross, Some(AttackPhase.Settled)))

  private def scenario(text: String, answers: Either[AIError, Json]*) =
    val message = TranslateCoachTacticMessage(at, home, Some(fixture), tactic.formation, Some(a.lineup), None, text)
    for
      calls <- Ref.of[IO, Vector[JsonObject]](Vector.empty)
      prompt = message.prompt(homeRoster)
      result <- message.translate(homeRoster, feedback => calls.getAndUpdate(_ :+ feedback).map(prior => answers(prior.size)))
      requests <- calls.get
      _ <- IO(assert(requests.size == answers.size && requests.size <= 2 && requests.head.isEmpty))
      _ <- IO(assert(prompt.input == text && prompt.task == AITask.TacticTranslation &&
        prompt.context.hcursor.get[Json]("capabilities").contains(TacticCatalog.forCoach)))
    yield (result, Json.fromJsonObject(requests.last))

  def corrections: IO[Unit] =
    val a = unsupported(receiver, "无法指定接球人")
    val b = unsupported(cover, "没有防守回撤")
    val missed = unsupported(cross, "传中不支持阵地战")
    val combined = unsupported(s"$receiver，$cross", "无法指定接球人")
    val mixed = Vector(receiver, pair, cross, cover, unknown).mkString("，") + "。"
    val two = s"$pair；$cross"
    for
      recovered <- scenario(s"$receive。$cover", Right(answer(unsupported(receive, "误判回撤接应"), b)),
        Right(answer(row(receive, drop), b)))
      _ <- IO {
        val feedback = recovered._2.hcursor.get[Vector[Json]]("review").toOption.get
        assert(feedback.head == Json.obj("source" -> receive.asJson, "recheck" -> true.asJson))
        assert(!recovered._2.noSpaces.contains("误判回撤接应"))
        val items = recovered._1.toOption.get.items
        assert(items.head.translation.asInstanceOf[Translation.Proposed].rules == Vector(support))
        assert(items.last.translation.isInstanceOf[Translation.Unsupported])
      }
      _ <- scenario(two, Right(answer(good, validCross))).map((result, _) => assert(result.exists(_.items.length == 2)))
      fixed <- scenario(mixed, Right(answer(a, good, missed, b, ask)), Right(answer(a, validCross, b)))
      _ <- IO {
        val result = fixed._1.toOption.get
        val review = fixed._2.hcursor.get[Vector[Json]]("review").toOption.get
        assert(review.map(_.hcursor.get[String]("source").toOption.get) == Vector(receiver, cross, cover))
        val rows = result.items.toVector
        assert(rows.map(_.source) == Vector(receiver, pair, cross, cover, unknown))
        assert(rows.collect { case r if r.translation.isInstanceOf[Translation.Proposed] => r.source } == Vector(pair, cross))
        assert(rows.last.translation == Translation.NeedsClarification("谁前插？"))
        assert(result.asJson.as[TranslationResult].contains(result))
      }
      corrected <- scenario(two, Right(answer(wrong, validCross)), Right(answer(good)))
      _ <- IO(assert(corrected._2.noSpaces.contains("未知球员") &&
        corrected._1.exists(_.items.head.translation.isInstanceOf[Translation.Proposed])))
      split <- scenario(s"$receiver，$cross；$pair；$cover", Right(answer(combined, good, b)), Right(answer(a, validCross, b)))
      _ <- IO {
        val items = split._1.toOption.get.items.toVector
        assert(items.map(_.source) == Vector(receiver, cross, pair, cover))
        assert(items.head.translation == Translation.Unsupported(cats.data.NonEmptyVector.one("无法指定接球人")))
        assert(items(1).translation.isInstanceOf[Translation.Proposed])
        assert(items(2).translation.asInstanceOf[Translation.Proposed].rules.size == 2)
      }
      _ <- Vector(answer(validCross), answer(a, validCross, good), answer(validCross, a), answer(a, row(cross, wide.replace("-1","5"))))
        .foldLeft(IO.unit) { (prev, reply) =>
          prev *> scenario(s"$receiver，$cross；$pair", Right(answer(combined, good)), Right(reply)).map { (r, _) =>
            val items = r.toOption.get.items
            assert(items.length == 2 && items.head.translation.isInstanceOf[Translation.Unsupported])
            assert(items.last.translation.isInstanceOf[Translation.Proposed])
          }
        }
      _ <- scenario(capped, Right(answer(cappedPlay(12))), Right(answer(good, unsupported("最多一人打身后", "无上限"))))
        .map((r, _) => assert(r.exists(_.items.toVector.map(_.translation) == Vector(Translation.Unverified))))
      _ <- scenario(two, Right(answer(good)), Right(answer(good, validCross))).map((r, feedback) =>
        assert(r.exists(_.items.length == 2) && feedback.hcursor.downField("retry").succeeded))
      _ <- scenario(pair, Left(AIError.InvalidOutput), Right(answer(good))).map((r, _) => assert(r.isRight))
      _ <- scenario(pair, Left(AIError.InvalidOutput), Left(AIError.InvalidOutput)).map((r, _) => assert(r.isLeft))
      _ <- scenario(pair, Left(AIError.Timeout)).map((r, _) => assert(r == Left(AIError.Timeout)))
      _ <- Vector(Left(AIError.Timeout), Right(answer(wrong)), Right(answer(validCross))).foldLeft(IO.unit) { (prev, fail) =>
        prev *> scenario(two, Right(answer(wrong, validCross)), fail).map { (r, _) =>
          val items = r.toOption.get.items
          assert(items.head.translation == Translation.Unverified)
          assert(items.last.translation.isInstanceOf[Translation.Proposed])
        }
      }
    yield ()
