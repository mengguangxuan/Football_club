package services.system

import cats.effect.IO
import io.circe.Json
import io.circe.parser.parse
import java.sql.Connection
import services.career.objects.CareerSetup
import services.squad.objects.CoachControl
import services.accounts.api.ResolveSessionMessage
import services.accounts.objects.Account
import services.system.api.APIRoute

private[system] object RouteAccess:
  private[system] def signedIn(route: APIRoute, body: String, token: Option[String], connection: Connection): IO[APIRoute.Result] =
    authenticate(token, body, connection) { (account, session, payload) =>
      val trusted = payload.mapObject(_.add("accountId", Json.fromString(account.id))
        .add("sessionToken", Json.fromString(session)))
      route.run(trusted.noSpaces, connection)
    }

  private[system] def career(route: APIRoute, body: String, token: Option[String], connection: Connection): IO[APIRoute.Result] =
    trustedCareer(route, body, token, connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(payload) => route.run(payload.noSpaces, connection)
    }

  private def trustedCareer(route: APIRoute, body: String, token: Option[String], connection: Connection): IO[APIRoute.Result] =
    authenticate(token, body, connection) { (account, _, payload) =>
      val cursor = payload.hcursor
      val ids = Vector(cursor.get[String]("worldId").toOption, cursor.downField("write").get[String]("worldId").toOption).flatten
      val eligibleSetup = route.name != "createworld" || account.clubId.exists { selected =>
        cursor.get[CareerSetup]("setup").exists { setup =>
          val playerTeams = setup.appointments.filter(_.control == CoachControl.Player)
          playerTeams.map(_.teamId.value) == Vector(selected)
        }
      }
      if account.clubId.isEmpty || ids.isEmpty || ids.exists(_ != account.id) || !eligibleSetup then
        IO.pure(Left(403 -> APIRoute.errorBody("Forbidden", "只能操作本人所选球队的生涯存档")))
      else IO.pure(Right(payload.mapObject(_.add("actor", Json.fromString(account.id)))))
    }

  def deferred(route: APIRoute, body: String, token: Option[String], db: Database,
      prepare: services.system.api.DeferredRoute.Prepare): IO[(Int, Json)] =
    db.runTransaction { c =>
      trustedCareer(route, body, token, c).flatMap {
        case Left(error) => IO.pure(Left(error))
        case Right(trusted) => prepare(trusted.noSpaces, c)
      }
    }.flatMap {
      case Left(error) => IO.pure(error)
      case Right(job) => job.flatMap(commit => db.runRoute(c => career(commit, body, token, c)))
    }

  private def authenticate(token: Option[String], body: String, connection: Connection)(
    action: (Account, String, Json) => IO[APIRoute.Result]
  ): IO[APIRoute.Result] =
    token.fold(IO.pure(Option.empty[(Account, String)])) { value =>
      ResolveSessionMessage(value).plan(connection).map(_.map(_ -> value))
    }.flatMap {
      case None => IO.pure(Left(401 -> APIRoute.errorBody("Unauthorized", "请先登录")))
      case Some((account, value)) =>
        parse(body) match
          case Right(payload) if payload.isObject => action(account, value, payload)
          case _ => IO.pure(Left(400 -> APIRoute.errorBody("InvalidRequest", "请求必须是 JSON 对象")))
    }
