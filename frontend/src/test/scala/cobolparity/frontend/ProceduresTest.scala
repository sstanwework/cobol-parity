package cobolparity.frontend

import cobolparity.frontend.Ir.{display, stopRun}
import cobolparity.frontend.Src.*
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** Paragraphs, sections and their names, GO TO and EXIT. The corpus programs show what GnuCOBOL makes of them. */
class ProceduresTest extends Checks:

  /** A program with the items A, PIC 9, and T, PIC X, and the condition name C. Its statements start at line 9. */
  private def source(lines: String*): Array[Byte] =
    withData("01  A PIC 9.", "88  C VALUE 1.", "01  T PIC X.")(lines*)

  /** @param line the position in `lines` of the one with the mistake */
  private def assertNot(line: Int, construct: String, lines: String*): Unit =
    assertRejected(source(lines*), construct, line + 9)

  private def paragraph(name: String, line: Int, statements: Statement*): Procedure =
    Procedure(name, false, statements.asJava, line)

  private def section(name: String, line: Int, statements: Statement*): Procedure =
    Procedure(name, true, statements.asJava, line)

  private def goTo(index: Int, line: Int): Statement = GoTo(ProcedureReference(index), line)

  /** The positions of the paragraphs and sections that the GO TO statements of a program name, in source order. */
  private def targets(lines: String*): Seq[Int] =
    val program = Frontend.compile(source(lines*))
    (program.statements.asScala ++ program.procedures.asScala.flatMap(_.statements.asScala)).collect {
      case g: GoTo => g.target.index
    }.toSeq

  // Headers

  @Test def statementsBelongToTheHeaderInFrontOfThem(): Unit =
    val program = Frontend.compile(source(
      "    DISPLAY 'A'. DISPLAY 'B'.",
      "P-1.",
      "    DISPLAY 'C'.",
      "s-1 section.",
      "P-2. P-3. DISPLAY 'D'.",
      "    STOP RUN.",
    ))
    assertEquals(Ir.statements(display(9, true, "A"), display(9, true, "B")), program.statements)
    assertEquals(
      Seq(
        paragraph("P-1", 10, display(11, true, "C")),
        section("S-1", 12),
        paragraph("P-2", 13),
        paragraph("P-3", 13, display(13, true, "D"), stopRun(14)),
      ).asJava,
      program.procedures,
    )

  @Test def onlyDigitsCanBeAName(): Unit =
    val names = Frontend.compile(source("0100.", "100.", "7 SECTION.", "    STOP RUN.")).procedures.asScala.map(_.name)
    assertEquals(Seq("0100", "100", "7"), names.toSeq)

  @Test def headersThatAreWrong(): Unit =
    val name = "P" * 63
    assertEquals(name, Frontend.compile(source(s"$name.")).procedures.get(0).name)
    assertNot(0, "paragraph name longer than 63 characters", name + "P.")
    assertNot(0, "reserved word TIMES as paragraph name", "TIMES.")
    assertNot(0, "reserved word PROCESS as paragraph name", "Process.")
    assertNot(0, "reserved word CONSOLE as paragraph name", "CONSOLE.")
    assertNot(0, "reserved word SYSOUT as section name", "SYSOUT SECTION.")
    assertNot(0, "section header without a period", "S-1 SECTION DISPLAY 'A'.")
    assertNot(0, "segment number of a section", "S-1 SECTION 10.")
    assertNot(0, "DECLARATIVES", "DECLARATIVES.")
    assertNot(0, "unknown word P-1", "P-1 DISPLAY 'A'.")
    assertNot(0, "numeric literal where a statement is expected", "+1.")
    assertNot(0, "numeric literal where a statement is expected", "1.5.")

  @Test def aHeaderStartsASentence(): Unit =
    assertNot(1, "unknown word P-1", "    DISPLAY 'A' CONTINUE", "P-1.")
    assertNot(0, "unknown word P-1", "    IF A = 1 CONTINUE P-1.")
    assertNot(1, "numeric literal where a statement is expected", "    CONTINUE", "100.")
    assertNot(1, "last sentence without a closing period", "P-1.", "    DISPLAY 'A'")

  @Test def namesThatAreTakenAlready(): Unit =
    assertNot(0, "paragraph A with the name of a data item", "A.")
    assertNot(0, "section T with the name of a data item", "T SECTION.")
    assertNot(0, "paragraph C with the name of a data item", "C.")
    assertNot(1, "section P-1 with the name of a paragraph", "P-1.", "P-1 SECTION.")
    assertNot(1, "section S-1 with the name of a section", "S-1 SECTION.", "S-1 SECTION.")
    assertNot(2, "paragraph S-1 with the name of a section", "S-1 SECTION.", "S-2 SECTION.", "S-1.")

  // Names in statements

  @Test def aNameCanStandInFrontOfItsParagraph(): Unit =
    assertEquals(Seq(1, 0), targets("    GO TO P-2.", "P-1.", "P-2.", "    GO p-1."))

  @Test def aNameMeansTheOwnSectionFirst(): Unit =
    val lines = Seq("P-1.", "S-1 SECTION.", "P-1.", "S-2 SECTION.", "P-2.")
    assertEquals(Seq(0), targets("    GO TO P-1." +: lines*))
    assertEquals(Seq(2), targets((lines.take(3) :+ "    GO TO P-1.") ++ lines.drop(3)*))
    assertRejected(source(lines :+ "    GO TO P-1."*), "paragraph P-1, which is there more than once", 14)
    val qualified = Seq("    GO TO P-1 OF S-1.", "    GO TO P-1 IN S-1.", "    GO TO S-1.")
    assertEquals(Seq(2, 2, 1), targets(lines ++ qualified*))

  @Test def namesThatMeanNothing(): Unit =
    assertNot(0, "undefined paragraph P-1", "    GO TO P-1.")
    assertNot(0, "undefined paragraph A", "    GO TO A.")
    assertNot(0, "undefined paragraph 7", "    GO TO 7.", "07.")
    assertNot(0, "undefined section S-1", "    GO TO P-1 OF S-1.", "P-1.")
    assertNot(0, "undefined section P-2", "    GO TO P-1 OF P-2.", "P-2.", "P-1.")
    assertNot(0, "undefined paragraph P-1 OF S-1", "    GO TO P-1 OF S-1.", "P-1.", "S-1 SECTION.")
    assertNot(0, "undefined paragraph S-1 OF S-1", "    GO TO S-1 OF S-1.", "S-1 SECTION.")
    val twice = Seq("S-1 SECTION.", "P-1.", "P-1.")
    assertNot(0, "paragraph P-1 OF S-1, which is there more than once", "    GO TO P-1 OF S-1." +: twice*)
    assertNot(0, "WHEN as the name of a section", "    GO TO P-1 OF WHEN.")

  @Test def aNumberIsQualifiedByANumberOnly(): Unit =
    assertEquals(Seq(1), targets("    GO TO 7 OF 42.", "42 SECTION.", "7."))
    assertEquals(Seq(1), targets("    GO TO 7A OF S-1.", "S-1 SECTION.", "7A."))
    val problem = ", where only one of the names is a number"
    assertNot(0, "paragraph 7 OF S-1" + problem, "    GO TO 7 OF S-1.", "S-1 SECTION.", "7.")
    assertNot(0, "paragraph P-1 OF 42" + problem, "    GO TO P-1 IN 42.", "42 SECTION.", "P-1.")
    assertNot(0, "paragraph 7 OF 7A" + problem, "    GO TO 7 OF 7A.", "7A SECTION.", "7.")

  @Test def theFirstWrongNameIsReported(): Unit =
    assertNot(1, "undefined paragraph Y", "P-1.", "    IF A = 1 GO TO Y.", "    GO TO X.")
    assertNot(1, "undefined paragraph Y", "P-1.", "    ADD 1 TO A SIZE ERROR GO TO Y.", "    GO TO X.")

  // GO TO and EXIT

  @Test def goToInsideOfOtherStatements(): Unit =
    val program = Frontend.compile(source(
      "    GO TO P-1.",
      "    EVALUATE A WHEN 1 GO TO P-2 WHEN OTHER GO TO P-1.",
      "    COMPUTE A = 1 SIZE ERROR GO TO P-2 NOT SIZE ERROR GO TO P-1.",
      "    DIVIDE A BY 2 GIVING A REMAINDER A SIZE ERROR GO TO P-2.",
      "P-1.",
      "P-2.",
    ))
    val statements = program.statements
    val choice = statements.get(1).asInstanceOf[Choice]
    assertEquals(goTo(0, 9), statements.get(0))
    assertEquals(Ir.statements(goTo(1, 10)), choice.branches.get(0).statements)
    assertEquals(Ir.statements(goTo(0, 10)), choice.otherwise)
    assertEquals(
      SizeErrorPhrases(Ir.statements(goTo(1, 11)), Ir.statements(goTo(0, 11))),
      statements.get(2).asInstanceOf[Compute].phrases,
    )
    assertEquals(
      SizeErrorPhrases(Ir.statements(goTo(1, 12)), Ir.statements()),
      statements.get(3).asInstanceOf[DivideWithRemainder].phrases,
    )

  @Test def goToDepending(): Unit =
    def depending(targets: Int*): Statement =
      GoToDepending(targets.map(ProcedureReference(_)).asJava, DataReference("A"), 9)
    val paragraphs = Seq("P-1.", "S-1 SECTION.", "P-1.", "2.")
    for (words, expected) <- Seq(
        "GO TO P-1 DEPENDING ON A." -> depending(0),
        "GO TO S-1 P-1 OF S-1 2 2 DEPENDING ON A." -> depending(1, 2, 3, 3),
        "GO S-1 P-1 DEPENDING A." -> depending(1, 0),
      )
    do assertEquals(Ir.statements(expected), Frontend.compile(source(s"    $words" +: paragraphs*)).statements)

  @Test def goToThatIsWrong(): Unit =
    assertNot(0, "GO TO without a paragraph", "    GO TO.", "P-1.")
    assertNot(0, "DISPLAY as the name of a paragraph", "    GO TO DISPLAY 'A'.", "P-1.")
    assertNot(0, "alphanumeric literal as the name of a paragraph", "    GO TO 'P-1'.", "P-1.")
    assertNot(0, "GO TO with several paragraphs and without DEPENDING ON", "    GO TO P-1 P-1.", "P-1.")
    assertNot(0, "GO TO ... DEPENDING ON numeric literal", "    GO TO P-1 DEPENDING ON 1.", "P-1.")
    assertNot(0, "alphanumeric item T as the number of GO TO ... DEPENDING ON", "    GO TO P-1 DEPENDING ON T.", "P-1.")
    assertNot(0, "condition name C as a data name", "    GO TO P-1 DEPENDING ON C.", "P-1.")
    assertNot(0, "undefined data name P-1", "    GO TO P-1 DEPENDING ON P-1.", "P-1.")

  @Test def exit(): Unit =
    assertAccepted(source("    EXIT. EXIT EXIT."), Continue(9), Continue(9), Continue(9))
    assertAccepted(
      source("    EXIT PARAGRAPH EXIT SECTION."),
      Exit(Exit.Part.PARAGRAPH, 9),
      Exit(Exit.Part.SECTION, 9),
    )
    assertNot(0, "EXIT PERFORM outside of an inline PERFORM", "    EXIT PERFORM.")
    assertNot(0, "EXIT PROGRAM", "    EXIT PROGRAM.")
    assertNot(0, "EXIT FUNCTION", "    EXIT FUNCTION.")
