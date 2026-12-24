ThisBuild / scalaVersion := "3.3.3"

name := "football-backend"
Compile / mainClass := Some("services.system.Main")

libraryDependencies ++= Seq(
  "io.circe" %% "circe-generic" % "0.14.9",
  "io.circe" %% "circe-parser" % "0.14.9",
  "org.typelevel" %% "cats-effect" % "3.5.4",
  "org.xerial" % "sqlite-jdbc" % "3.46.1.0"
)

// Package the same dated reference prices used by the transfer screen.
Compile / resourceGenerators += Def.task {
  val prices = baseDirectory.value.getParentFile / "frontend/src/pages/transfers/marketValues.json"
  val out = (Compile / resourceManaged).value / "marketValues.json"
  IO.copyFile(prices, out)
  Seq(out)
}.taskValue
