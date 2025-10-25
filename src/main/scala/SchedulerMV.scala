import java.io.{File, FileInputStream, FileOutputStream, PrintWriter}
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

import org.apache.poi.ss.usermodel._
import org.apache.poi.xssf.usermodel.XSSFWorkbook

object SchedulerMV {
  def main(args: Array[String]): Unit = {
    println("[info] SchedulerMV starting (two-phase heuristic - article profile)")

    val examsFile = new File("exams_isis_fisi_mate_201920.xlsx")
    val studentsFile = new File("students_isis_fisi_mate_201920.xlsx")
    val roomsFile = new File("rooms.xlsx")

    if (!examsFile.exists() || !studentsFile.exists() || !roomsFile.exists()) {
      System.err.println("One or more input files not found in repository root. Expected: exams_..., students_..., rooms.xlsx")
      System.exit(2)
    }

    val studentRows = readXlsxRows(studentsFile)
    val examRows = readXlsxRows(examsFile)
    val roomRows = readXlsxRows(roomsFile)

    // build section -> students map (primary source: students file)
    val sectionToStudents = scala.collection.mutable.Map[String, scala.collection.mutable.Set[String]]()
    for (row <- studentRows) {
      if (row.nonEmpty) {
        val studentId = row.head.trim
        val sections = row.drop(1).map(_.trim).filter(_.nonEmpty)
        for (sec <- sections) {
          val sset = sectionToStudents.getOrElseUpdate(sec, scala.collection.mutable.Set[String]())
          sset += studentId
        }
      }
    }

    // If exams sheet lists sections not present in students file, add them with 0 students
    val examIds = examRows.flatMap(_.headOption).map(_.trim).filter(_.nonEmpty).toSet
    for (e <- examIds) if (!sectionToStudents.contains(e)) sectionToStudents(e) = scala.collection.mutable.Set()

    // parse rooms: expect first column id, second column capacity (numeric)
    val rooms: Seq[(String, Int)] = roomRows.flatMap { r =>
      r.headOption.map(_.trim).filter(_.nonEmpty).map { id =>
        val cap = r.drop(1).headOption.flatMap { s =>
          try Some(s.trim.toDouble.toInt) catch { case _: Throwable => None }
        }.getOrElse(0)
        (id, cap)
      }
    }

    val totalCapacity = rooms.map(_._2).sum
    val defaultTimeslots = 22 // Bucknell as paper: 22 slots

    println(s"Total sections: ${sectionToStudents.size}, rooms: ${rooms.size}, total capacity per timeslot: $totalCapacity")

    // Article profile: N = 17..21, phase1 timeout per N = 1800s, phase2 timeout = 14400s
    val Ns = 17 to 21
    val phase1TimeoutPerN = 1800 // seconds
    val phase2Timeout = 14400 // seconds

    val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
    val outDir = new File(s"results/run_$timestamp")
    outDir.mkdirs()

    // Helper: greedy assign function
    def greedyAssign(groups: Seq[String], fixed: Map[String, Int], timeslots: Int, capacityPerSlot: Int): Map[String, Int] = {
      val assignment = scala.collection.mutable.Map[String, Int]()
      assignment ++= fixed
      val load = Array.fill(timeslots)(0)
      // initialize loads with fixed
      for ((g, t) <- fixed) load(t) += sectionToStudents.getOrElse(g, Set()).size

      val remaining = groups.filterNot(fixed.contains)
      // sort by descending size
      val sorted = remaining.sortBy(g => - sectionToStudents.getOrElse(g, Set()).size)
      for (g <- sorted) {
        // choose timeslot with minimal additional student overlap and within capacity
        val sizes = sectionToStudents.getOrElse(g, Set()).size
        val best = (0 until timeslots).map { t =>
          val conflict = assignment.filter { case (og, ot) => ot == t }
            .keys
            .map(og => sectionToStudents.getOrElse(og, scala.collection.mutable.Set.empty[String]).intersect(sectionToStudents.getOrElse(g, scala.collection.mutable.Set.empty[String])).size)
            .foldLeft(0)((a: Int, b: Int) => a + b)
          val newLoad = load(t) + sizes
          (t, conflict, newLoad)
        }.filter(_._3 <= capacityPerSlot)
          .sortBy { case (t, conflict, newLoad) => (conflict, newLoad) }
        if (best.nonEmpty) {
          val (t, _, newLoad) = best.head
          assignment(g) = t
          load(t) = newLoad
        } else {
          // no slot within capacity -> assign to smallest load ignoring capacity
          val t = load.zipWithIndex.minBy(_._1)._2
          assignment(g) = t
          load(t) += sizes
        }
      }
      assignment.toMap
    }

    // Phase 1: for each N in Ns, pick top-N groups and run greedyAssign (simulate timeout by instrumentation)
    val groupsAll = sectionToStudents.keys.toSeq
    val groupsBySize = groupsAll.sortBy(g => - sectionToStudents.getOrElse(g, Set()).size)

    val phase1Solutions = scala.collection.mutable.ArrayBuffer[(Int, Map[String, Int])]()
    for (N <- Ns) {
      val selected = groupsBySize.take(math.min(N, groupsBySize.size))
      println(s"[phase1] Running phase1 for N=$N (selected=${selected.size}) -- timeout ${phase1TimeoutPerN}s (simulated)")
      val fixed = Map.empty[String, Int]
      val sol = greedyAssign(selected, fixed, defaultTimeslots, math.max(1, totalCapacity))
      phase1Solutions += ((N, sol))
      println(s"[phase1] N=$N assigned ${sol.size} groups")
    }

    // Choose best phase1 solution by simple quality metric: sum of conflicts (lower better)
    def quality(assign: Map[String, Int]): Int = {
      val pairs = assign.toSeq.combinations(2)
      pairs.foldLeft(0) { case (acc, Seq((g1, t1), (g2, t2))) =>
        if (t1 == t2) acc + sectionToStudents.getOrElse(g1, scala.collection.mutable.Set.empty[String]).intersect(sectionToStudents.getOrElse(g2, scala.collection.mutable.Set.empty[String])).size
        else acc
      }
    }

    val bestPhase1 = phase1Solutions.minBy { case (_, sol) => quality(sol) }
    println(s"[phase1] Selected N=${bestPhase1._1} as best initial fix (conflict score=${quality(bestPhase1._2)})")

    // Phase 2: fix those assignments and assign remaining groups
    val fixedAssignments = bestPhase1._2
    println(s"[phase2] Starting phase2 (timeout ${phase2Timeout}s simulated) with ${fixedAssignments.size} fixed groups")
    val remainingGroups = groupsAll.filterNot(fixedAssignments.contains)
    val finalAssign = greedyAssign(groupsAll, fixedAssignments, defaultTimeslots, math.max(1, totalCapacity))

    // Produce output file: try to assign rooms per timeslot greedily by capacity
    val solFile = new File(outDir, "sol_1.txt")
    val pw = new PrintWriter(new FileOutputStream(solFile))
    try {
      pw.println("# MV two-phase heuristic solution (article profile)")
      pw.println(s"# phase1_N=${bestPhase1._1} phase1_conflicts=${quality(bestPhase1._2)}")
      // Build timeslot -> list of groups
      val tsToGroups = scala.collection.mutable.Map[Int, scala.collection.mutable.ListBuffer[String]]()
      for ((g, t) <- finalAssign) tsToGroups.getOrElseUpdate(t, scala.collection.mutable.ListBuffer()) += g
      // For each timeslot, pack groups into rooms greedily
      for (t <- 0 until defaultTimeslots) {
        val groups = tsToGroups.getOrElse(t, scala.collection.mutable.ListBuffer()).toSeq
        var roomIdx = 0
        var remCap = if (rooms.nonEmpty) rooms(roomIdx)._2 else Int.MaxValue
        for (g <- groups) {
          val size = sectionToStudents.getOrElse(g, Set()).size
          if (size <= remCap) {
            pw.println(s"Section:$g TimeSlot:$t Room:${if (rooms.nonEmpty) rooms(roomIdx)._1 else "Room_1"} Students:$size")
            remCap -= size
          } else {
            // find next room with capacity
            var placed = false
            var ri = roomIdx + 1
            while (ri < rooms.size && !placed) {
              if (rooms(ri)._2 >= size) {
                pw.println(s"Section:$g TimeSlot:$t Room:${rooms(ri)._1} Students:$size")
                placed = true
                roomIdx = ri
                remCap = rooms(ri)._2 - size
              } else ri += 1
            }
            if (!placed) {
              // no room big enough: assign to next room (overflow)
              val rid = if (rooms.nonEmpty) rooms(roomIdx % rooms.size)._1 else "Room_1"
              pw.println(s"Section:$g TimeSlot:$t Room:$rid Students:$size # overflow")
            }
          }
        }
      }
    } finally pw.close()

    println(s"Wrote solution to: ${solFile.getPath}")
    println("Finished SchedulerMV")
  }

  private def readXlsxRows(f: File): Seq[Seq[String]] = {
    val fis = new FileInputStream(f)
    try {
      val wb = new XSSFWorkbook(fis)
      val sheet = wb.getSheetAt(0)
      val rows = scala.collection.mutable.ArrayBuffer[Seq[String]]()
      val it = sheet.iterator()
      while (it.hasNext) {
        val r = it.next()
        val cells = scala.collection.mutable.ArrayBuffer[String]()
        val cellIt = r.cellIterator()
        while (cellIt.hasNext) {
          val c = cellIt.next()
          cells += getCellString(c)
        }
        rows += cells.toSeq
      }
      wb.close()
      rows.toSeq
    } finally fis.close()
  }

  private def getCellString(cell: Cell): String = cell.getCellType match {
    case CellType.STRING => cell.getStringCellValue
    case CellType.NUMERIC =>
      if (DateUtil.isCellDateFormatted(cell)) cell.getDateCellValue.toString
      else {
        val d = cell.getNumericCellValue
        if (d % 1.0 == 0) d.toLong.toString else d.toString
      }
    case CellType.BOOLEAN => cell.getBooleanCellValue.toString
    case CellType.FORMULA => cell.getCellFormula
    case _ => ""
  }
}
