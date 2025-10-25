import java.io.{File, FileInputStream, FileOutputStream, PrintWriter}
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

import org.apache.poi.ss.usermodel._
import org.apache.poi.xssf.usermodel.XSSFWorkbook

object MainParallel {
  def main(args: Array[String]): Unit = {
    val argv = args.mkString(" ")
    println(s"[info] running main.MainParallel $argv")

    // default paths (repo root)
    val examsFile = new File("exams_isis_fisi_mate_201920.xlsx")
    val studentsFile = new File("students_isis_fisi_mate_201920.xlsx")
    val roomsFile = new File("rooms.xlsx")

    if (!examsFile.exists() || !studentsFile.exists() || !roomsFile.exists()) {
      System.err.println("One or more input files not found in repository root. Expected:\n - exams_isis_fisi_mate_201920.xlsx\n - students_isis_fisi_mate_201920.xlsx\n - rooms.xlsx")
      System.exit(2)
    }

    // Read students file: each row -> first cell student id, rest cells section codes
    val studentRows = readXlsxRows(studentsFile)
    val examRows = readXlsxRows(examsFile)
    val roomRows = readXlsxRows(roomsFile)

    // Build a map section -> enrolled students count
    val sectionToStudents = scala.collection.mutable.Map[String, scala.collection.mutable.ListBuffer[String]]()
    for (row <- studentRows) {
      if (row.nonEmpty) {
        val studentId = row.head.trim
        val sections = row.drop(1).map(_.trim).filter(_.nonEmpty)
        for (sec <- sections) {
          val buf = sectionToStudents.getOrElseUpdate(sec, scala.collection.mutable.ListBuffer())
          buf += studentId
        }
      }
    }

    // Print section stats similar to logs
    for ((sec, students) <- sectionToStudents.toSeq.sortBy(_._1)) {
      println(s"Section: $sec has ${students.size} enrolled students")
    }

    println(s"Total sections discovered: ${sectionToStudents.size}")
    println(s"Total students rows read: ${studentRows.size}")
    println(s"Total rooms rows read: ${roomRows.size}")

    // Simple output folder (mimic structure)
    val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
    val outDir = new File(s"results/run_$timestamp")
    outDir.mkdirs()

    // Write a tiny sol file listing section -> room assignment (naive: choose first room)
    val roomIds = roomRows.flatMap(_.headOption).map(_.trim).filter(_.nonEmpty)
    val solFile = new File(outDir, "sol_1.txt")
    val pw = new PrintWriter(new FileOutputStream(solFile))
    try {
      pw.println("# Simple generated solution (not an optimized schedule)")
      var i = 0
      for ((sec, students) <- sectionToStudents.toSeq.sortBy(_._1)) {
        val room = if (roomIds.nonEmpty) roomIds(i % roomIds.size) else "Room_1"
        pw.println(s"Section:$sec Room:$room Students:${students.size}")
        i += 1
      }
    } finally pw.close()

    println(s"Wrote simple solution to: ${solFile.getPath}")
    println("Finished")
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
