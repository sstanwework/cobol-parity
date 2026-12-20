package cobolparity.frontend

import cobolparity.frontend.Src.withData
import cobolparity.ir.{Choice, Display, AlphanumericLiteral, Statement}
import org.junit.jupiter.api.Assertions.{assertEquals, assertFalse, assertTrue}
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** What the branches of an EVALUATE ask, and which statements belong to them. */
class EvaluateTest extends Checks:

  /** Three items and a condition name, then `lines` from source line 10. */
  private def source(lines: String*): Array[Byte] =
    withData("01  A PIC 9(3).", "    88 N VALUE 3.", "01  B PIC 9(3).", "01  X PIC X(3).")(lines*)

  /** Writes an EVALUATE as its conditions and the texts that are displayed: `A = 1: T; OTHER: F`. */
  private def show(statements: java.util.List[Statement]): String = statements.asScala.map {
    case c: Choice =>
      val branches = c.branches.asScala.map(b => s"${Meaning.of(b.condition)}: ${show(b.statements)}")
      val otherwise = if c.otherwise.isEmpty then Nil else Seq(s"OTHER: ${show(c.otherwise)}")
      (branches ++ otherwise).mkString("[", "; ", "]")
    case d: Display =>
      d.operands.asScala.map { case t: AlphanumericLiteral => t.value; case other => other.toString }.mkString
    case other => other.toString
  }.mkString(" ")

  private def assertReads(expected: (String, String)*): Unit =
    for (statement, meant) <- expected do
      val lines = statement.split('\n').toSeq
      assertEquals(meant, show(Frontend.compile(source(lines*)).statements), statement)

  /** Both the subjects and the objects stand for the conditions that a WHEN asks. */
  private def assertMeans(subjects: String)(expected: (String, String)*): Unit =
    for (objects, meant) <- expected do
      assertReads(s"EVALUATE $subjects\nWHEN $objects\nDISPLAY 'T'." -> s"[$meant: T]")

  private def assertNot(statement: String, construct: String, line: Int = 10): Unit =
    assertRejected(source(statement.split('\n')*), construct, line)

  @Test def objectsForAValue(): Unit =
    assertMeans("A")(
      "1" -> "A = 1",
      "B" -> "A = B",
      "X" -> "A = X",
      "'1'" -> "A = '1'",
      "ZERO" -> "A = 0",
      "SPACES" -> "A = ' '",
      "B + 1" -> "A = (B + 1)",
      "(5)" -> "A = 5",
      "- B" -> "A = -(B)",
      "1000" -> "FALSE",
      "ANY" -> "TRUE",
      "NOT 1" -> "A <> 1",
      "NOT B" -> "A <> B",
      "NOT ZERO" -> "A <> 0",
      "NOT - B" -> "A <> -(B)",
    )
    assertMeans("5")("A" -> "5 = A", "A THRU B" -> "A <= 5 AND 5 <= B")
    assertMeans("A + B")("5" -> "(A + B) = 5", "A" -> "(A + B) = A")

  /** The lower end stands in front, and that is why it can be read in another way than the upper one. */
  @Test def ranges(): Unit =
    assertMeans("A")(
      "1 THRU 5" -> "1 <= A AND A <= 5",
      "1 THROUGH B" -> "1 <= A AND A <= B",
      "B + 1 THRU (B * 2)" -> "(B + 1) <= A AND A <= (B * 2)",
      "ZERO THRU 5" -> "0 <= A AND A <= 5",
      "NOT 1 THRU 5" -> "NOT (1 <= A AND A <= 5)",
      "1 THRU 1000" -> "1 <= A AND TRUE",
    )

  /** In an IF, parentheses around A would leave the comparison to the program. Here they do not count. */
  @Test def parenthesesAroundAValue(): Unit =
    assertMeans("(A)")(
      "1000" -> "FALSE",
      "('1000')" -> "FALSE",
      "1 THRU ('1000')" -> "1 <= A AND TRUE",
    )
    assertMeans("TRUE")("(A) < 1000" -> "A < 1000")

  @Test def trueAndFalseAsSubjects(): Unit =
    assertMeans("TRUE")(
      "A = 1" -> "A = 1",
      "A = 1 OR 2" -> "A = 1 OR A = 2",
      "NOT A = 1 OR 2" -> "NOT A = 1 OR A = 2",
      "N" -> "A = 3",
      "X NUMERIC" -> "X NUMERIC",
      "TRUE" -> "TRUE",
      "FALSE" -> "FALSE",
      "ANY" -> "TRUE",
    )
    assertMeans("FALSE")(
      "A = 1" -> "NOT A = 1",
      "A = 1 AND B = 2" -> "NOT (A = 1 AND B = 2)",
      "NOT N" -> "NOT NOT A = 3",
      "TRUE" -> "FALSE",
      "FALSE" -> "TRUE",
    )

  @Test def conditionsAsSubjects(): Unit =
    assertMeans("A = 1")("TRUE" -> "A = 1", "FALSE" -> "NOT A = 1", "ANY" -> "TRUE")
    assertMeans("N")("TRUE" -> "A = 3")
    assertMeans("NOT N")("TRUE" -> "NOT A = 3")
    assertMeans("A = 1 OR 2")("FALSE" -> "NOT (A = 1 OR A = 2)")
    assertMeans("X IS NUMERIC")("TRUE" -> "X NUMERIC")

  @Test def severalSubjects(): Unit =
    assertMeans("A ALSO B")("1 ALSO NOT 2" -> "A = 1 AND B <> 2", "1 THRU 2 ALSO 3" -> "(1 <= A AND A <= 2) AND B = 3")
    assertMeans("A ALSO TRUE ALSO N")("ANY ALSO B = 1 OR 2 ALSO FALSE" -> "TRUE AND (B = 1 OR B = 2) AND NOT A = 3")

  @Test def branches(): Unit =
    assertReads(
      "EVALUATE A WHEN 1 DISPLAY 'T' WHEN 2 DISPLAY 'U'." -> "[A = 1: T; A = 2: U]",
      "EVALUATE A WHEN 1 DISPLAY 'T' WHEN OTHER DISPLAY 'F'." -> "[A = 1: T; OTHER: F]",
      "EVALUATE A WHEN 1 DISPLAY 'T' END-EVALUATE DISPLAY 'U'." -> "[A = 1: T] U",
      "EVALUATE A WHEN 1 WHEN 2 DISPLAY 'T' DISPLAY 'U'." -> "[A = 1 OR A = 2: T U]",
      "EVALUATE A ALSO B\nWHEN 1 ALSO 2 WHEN 3 ALSO ANY DISPLAY 'T'." -> "[(A = 1 AND B = 2) OR (A = 3 AND TRUE): T]",
    )

  @Test def nested(): Unit =
    assertReads(
      "EVALUATE A WHEN 1\nEVALUATE B WHEN 2 DISPLAY 'T' WHEN 3 DISPLAY 'U'." -> "[A = 1: [B = 2: T; B = 3: U]]",
      "EVALUATE A WHEN 1\nEVALUATE B WHEN 2 DISPLAY 'T' END-EVALUATE\nWHEN 3 DISPLAY 'U'." ->
        "[A = 1: [B = 2: T]; A = 3: U]",
      "EVALUATE A WHEN 1\nEVALUATE B WHEN 2 DISPLAY 'T' WHEN OTHER DISPLAY 'F'\nWHEN 3 DISPLAY 'U'." ->
        "[A = 1: [B = 2: T; OTHER: F]; A = 3: U]",
      "EVALUATE A WHEN 1 IF B = 2 DISPLAY 'T'\nWHEN 3 DISPLAY 'U'." -> "[A = 1: [B = 2: T]; A = 3: U]",
      "IF B = 2 EVALUATE A WHEN 1 DISPLAY 'T'\nELSE DISPLAY 'F'." -> "[B = 2: [A = 1: T]; OTHER: F]",
    )

  /** Only the last statement of a WHEN counts, and not what stands inside of it. */
  @Test def whensBehindWhichTheNextOneIsTested(): Unit =
    def goesOn(statement: String): Boolean =
      val lines = s"$statement\nWHEN OTHER DISPLAY 'F'.\nP.".split('\n').toSeq
      Frontend.compile(source(("EVALUATE A WHEN 1" +: lines)*)).statements.getFirst match
        case c: Choice => c.branches.getFirst.goesOn
        case other     => throw AssertionError(other)
    val jump = "GO TO P DEPENDING ON A"
    for last <- Seq("EXIT", "exit", "CONTINUE EXIT", "DISPLAY 'T' EXIT", jump, s"DISPLAY 'T' $jump", s"$jump EXIT") do
      assertTrue(goesOn(last), last)
    for last <- Seq("CONTINUE", "EXIT CONTINUE", "EXIT DISPLAY 'T'", s"$jump CONTINUE", "GO TO P", "EXIT PARAGRAPH",
        "IF B = 1 EXIT END-IF", s"IF B = 1 $jump", "ADD 1 TO B SIZE ERROR EXIT", "PERFORM EXIT END-PERFORM",
        "EVALUATE B WHEN 1 EXIT END-EVALUATE") do
      assertFalse(goesOn(last), last)

  @Test def subjectsAndObjectsThatDoNotGoTogether(): Unit =
    assertNot("EVALUATE A WHEN TRUE DISPLAY 'T'.", "object TRUE for a value")
    assertNot("EVALUATE A WHEN 1 THRU FALSE DISPLAY 'T'.", "object FALSE for a value")
    assertNot("EVALUATE A WHEN A = 1 DISPLAY 'T'.", "condition as an object for a value")
    assertNot("EVALUATE A WHEN N DISPLAY 'T'.", "condition as an object for a value")
    assertNot("EVALUATE TRUE WHEN A DISPLAY 'T'.", "value where a condition is expected")
    assertNot("EVALUATE A = 1 WHEN B = 2 DISPLAY 'T'.", "object other than TRUE, FALSE or ANY for a condition")
    assertNot("EVALUATE 5 WHEN 5 DISPLAY 'T'.", "comparison of two literals")
    assertNot("EVALUATE A + 1 WHEN X DISPLAY 'T'.", "alphanumeric item X compared with an expression")

  @Test def objectsOutsideTheSubset(): Unit =
    assertNot("EVALUATE A WHEN > 5 DISPLAY 'T'.", "condition that is not complete")
    assertNot("EVALUATE A WHEN NUMERIC DISPLAY 'T'.", "class or sign condition without an operand in front")
    assertNot("EVALUATE A WHEN 5 OR 6 DISPLAY 'T'.", "value where a condition is expected")
    assertNot("EVALUATE A WHEN (NOT 5) DISPLAY 'T'.", "value where a condition is expected")
    assertNot("EVALUATE A WHEN NOT NOT 5 DISPLAY 'T'.", "value where a condition is expected")
    assertNot("EVALUATE A WHEN IS 5 DISPLAY 'T'.", "IS followed by numeric literal")
    assertNot("EVALUATE A WHEN ALL 'A' DISPLAY 'T'.", "ALL literal in a condition")
    assertNot("EVALUATE TRUE WHEN A = 1 THRU A = 2 DISPLAY 'T'.", "range of conditions")
    assertNot("EVALUATE TRUE WHEN (TRUE) DISPLAY 'T'.", "TRUE where an operand is expected")

  @Test def incompleteStatements(): Unit =
    assertNot("EVALUATE A DISPLAY 'T'.", "EVALUATE with DISPLAY where WHEN is expected")
    assertNot("EVALUATE WHEN 1 DISPLAY 'T'.", "WHEN where an operand is expected")
    assertNot("EVALUATE A WHEN DISPLAY 'T'.", "DISPLAY where an operand is expected")
    assertNot("EVALUATE A WHEN 1.", "WHEN with period where a statement is expected")
    assertNot("EVALUATE A WHEN 1 END-EVALUATE.", "WHEN with END-EVALUATE where a statement is expected")
    assertNot("EVALUATE A WHEN 1 THEN DISPLAY 'T'.", "unknown word THEN")
    assertNot("EVALUATE A WHEN 1 DISPLAY 'T'\nWHEN OTHER.", "WHEN OTHER with period where a statement is expected", 11)
    assertNot("EVALUATE A WHEN OTHER DISPLAY 'T'.", "WHEN OTHER without statements for a WHEN in front")
    assertNot("EVALUATE A WHEN 1\nWHEN OTHER DISPLAY 'T'.", "WHEN OTHER without statements for a WHEN in front", 11)
    assertNot("EVALUATE A WHEN 1 DISPLAY 'T'\nWHEN OTHER DISPLAY 'F'\nWHEN 2 DISPLAY 'U'.", "WHEN without EVALUATE", 12)
    assertNot("WHEN 1 DISPLAY 'T'.", "WHEN without EVALUATE")
    assertNot("END-EVALUATE.", "END-EVALUATE")

  @Test def numberOfObjects(): Unit =
    assertNot("EVALUATE A ALSO B WHEN 1 DISPLAY 'T'.", "WHEN with 1 objects for 2 subjects of EVALUATE")
    assertNot("EVALUATE A WHEN 1 ALSO 2 DISPLAY 'T'.", "WHEN with more objects than the 1 subjects of EVALUATE")
    val other = "WHEN OTHER without statements for a WHEN in front"
    assertNot("EVALUATE A ALSO B\nWHEN OTHER ALSO 2 DISPLAY 'T'.", other, 11)

  /** GnuCOBOL has the same limits. */
  @Test def limits(): Unit =
    def subjects(count: Int) =
      val also = Seq.fill(count - 1)("ALSO B")
      source((("EVALUATE A" +: also :+ "WHEN B") ++ also :+ "DISPLAY 'T'.")*)
    assertEquals(1, Frontend.compile(subjects(31)).statements.size)
    assertRejected(subjects(32), "EVALUATE with more than 31 subjects", 41)
    def nested(depth: Int) = source((Seq.fill(depth)("EVALUATE A WHEN 1") :+ "DISPLAY 'T'.")*)
    assertEquals(1, Frontend.compile(nested(31)).statements.size)
    assertRejected(nested(32), "EVALUATE nested more than 31 deep", 41)
