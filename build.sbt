name := "exam-scheduling"

version := "0.1"

scalaVersion := "2.13.12"

// Include OscaR sources present in the workspace (if they contain Scala packages)
unmanagedSourceDirectories in Compile += baseDirectory.value / "oscar" / "src"
// Also include local `code/` directory where some project sources live
unmanagedSourceDirectories in Compile += baseDirectory.value / "code"

// Excel reading for the orchestrator
libraryDependencies += "org.apache.poi" % "poi-ooxml" % "5.2.3"
