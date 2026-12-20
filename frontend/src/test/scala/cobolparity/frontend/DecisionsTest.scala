package cobolparity.frontend

import cobolparity.frontend.Ir.display
import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** Which statements belong to which branch of an IF. */
class DecisionsTest extends Checks:

  /** Two numeric items, then `statements` from source line 8. */
  private def source(statements: String*): Array[Byte] =
    withData("01  A PIC 9.", "01  B PIC 9.")(statements*)

  private def is(item: String, number: String): Condition =
    Relation(DataReference(item), RelationalOperator.EQUAL, Ir.number(number))

  private val a = is("A", "1")
  private val b = is("B", "2")

  private def branch(condition: Condition, statements: Statement*): Branch = Branch(condition, statements.asJava)

  private def choice(line: Int, branches: Branch*)(otherwise: Statement*): Choice =
    Choice(branches.asJava, otherwise.asJava, line)

  private def show(line: Int, text: String): Display = display(line, true, text)

  private def assertReads(lines: String*)(statements: Statement*): Unit =
    assertAccepted(source(lines*), statements*)

  private def assertNot(statement: String, construct: String, line: Int = 8): Unit =
    assertRejected(source(statement.split('\n')*), construct, line)

  @Test def ifAndElse(): Unit =
    val both = choice(8, branch(a, show(8, "T")))(show(8, "F"))
    assertReads("IF A = 1 DISPLAY 'T' ELSE DISPLAY 'F' END-IF.")(both)
    assertReads("IF A = 1 THEN DISPLAY 'T' ELSE DISPLAY 'F' END-IF.")(both)
    assertReads("IF A = 1 DISPLAY 'T' ELSE DISPLAY 'F'.")(both)
    assertReads("IF A = 1 DISPLAY 'T' END-IF.")(choice(8, branch(a, show(8, "T")))())
    assertReads("IF A = 1 DISPLAY 'T'.")(choice(8, branch(a, show(8, "T")))())

  @Test def statementsGoOnUpToThePeriodOrEndIf(): Unit =
    assertReads("IF A = 1 DISPLAY 'T'", "DISPLAY 'U'.", "DISPLAY 'V'.")(
      choice(8, branch(a, show(8, "T"), show(9, "U")))(),
      show(10, "V"),
    )
    assertReads("IF A = 1 DISPLAY 'T' END-IF", "DISPLAY 'U'.")(choice(8, branch(a, show(8, "T")))(), show(9, "U"))

  @Test def elseBelongsToTheNearestIf(): Unit =
    val inner = choice(9, branch(b, show(9, "T")))(show(10, "F"))
    assertReads("IF A = 1", "IF B = 2 DISPLAY 'T'", "ELSE DISPLAY 'F'.")(choice(8, branch(a, inner))())
    val closed = choice(9, branch(b, show(9, "T")))()
    assertReads("IF A = 1", "IF B = 2 DISPLAY 'T' END-IF", "ELSE DISPLAY 'F'.")(
      choice(8, branch(a, closed))(show(10, "F"))
    )
    val both = choice(9, branch(b, show(9, "T")))(show(10, "F"))
    assertReads("IF A = 1", "IF B = 2 DISPLAY 'T'", "ELSE DISPLAY 'F'", "ELSE DISPLAY 'G'.")(
      choice(8, branch(a, both))(show(11, "G"))
    )

  @Test def elseIf(): Unit =
    val second = choice(9, branch(b, show(9, "B")))(show(10, "C"))
    assertReads("IF A = 1 DISPLAY 'A'", "ELSE IF B = 2 DISPLAY 'B'", "ELSE DISPLAY 'C'.")(
      choice(8, branch(a, show(8, "A")))(second)
    )

  @Test def continueStatements(): Unit =
    assertReads("CONTINUE.")(Continue(8))
    assertReads("IF A = 1 CONTINUE ELSE CONTINUE CONTINUE.")(
      choice(8, branch(a, Continue(8)))(Continue(8), Continue(8))
    )

  /** An ELSE or END-IF ends the phrase, and the other phrase ends an IF inside the first one. */
  @Test def sizeErrorPhrases(): Unit =
    def add(phrases: SizeErrorPhrases) =
      Update(Operator.ADD, Ir.number("1"), Seq(Receiver(DataReference("A"), false)).asJava, phrases, 8)
    def phrases(error: Statement*)(none: Statement*) = SizeErrorPhrases(error.asJava, none.asJava)
    assertReads("IF A = 1", "ADD 1 TO B SIZE ERROR DISPLAY 'E'", "ELSE DISPLAY 'F' END-IF.")(
      choice(
        8,
        branch(
          a,
          Update(
            Operator.ADD,
            Ir.number("1"),
            Seq(Receiver(DataReference("B"), false)).asJava,
            phrases(show(9, "E"))(),
            9,
          ),
        ),
      )(show(10, "F"))
    )
    assertReads("ADD 1 TO A SIZE ERROR", "IF B = 2 DISPLAY 'T'", "NOT SIZE ERROR DISPLAY 'N'.")(
      add(phrases(choice(9, branch(b, show(9, "T")))())(show(10, "N")))
    )

  @Test def branchesWithoutStatements(): Unit =
    assertNot("IF A = 1 ELSE DISPLAY 'F'.", "IF with ELSE where a statement is expected")
    assertNot("IF A = 1 END-IF.", "IF with END-IF where a statement is expected")
    assertNot("IF A = 1.", "IF with period where a statement is expected")
    assertNot("IF A = 1 DISPLAY 'T' ELSE END-IF.", "ELSE with END-IF where a statement is expected")
    assertNot("IF A = 1 DISPLAY 'T' ELSE.", "ELSE with period where a statement is expected")

  @Test def wordsWithoutTheirStatement(): Unit =
    assertNot("ELSE DISPLAY 'F'.", "ELSE without IF")
    assertNot("IF A = 1 DISPLAY 'T'.\nELSE DISPLAY 'F'.", "ELSE without IF", 9)
    assertNot("IF A = 1 DISPLAY 'T' ELSE DISPLAY 'F' ELSE DISPLAY 'G'.", "ELSE without IF")
    assertNot("DISPLAY 'T' END-IF.", "END-IF")
    assertNot("IF A = 1 THEN THEN DISPLAY 'T'.", "unknown word THEN")

  @Test def statementsOutsideTheSubset(): Unit =
    assertNot("IF A = 1 NEXT SENTENCE ELSE DISPLAY 'F'.", "NEXT SENTENCE")
    assertNot("IF A = 1 DISPLAY 'T' ELSE NEXT SENTENCE.", "NEXT SENTENCE")
    assertNot("IF A = 1 PERFORM P.", "undefined paragraph P")
    assertNot("IF A = 1 DISPLAY 'T' PERFORM P.", "undefined paragraph P")

  @Test def deepNesting(): Unit =
    def nested(depth: Int) = source((Seq.fill(depth)("IF A = 1") :+ "STOP RUN.")*)
    assertEquals(1, Frontend.compile(nested(100)).statements.size)
    assertRejected(nested(101), "IF statements nested more than 100 deep", 108)
    def elseIf(depth: Int) = source((Seq.fill(depth)("IF A = 1 STOP RUN ELSE") :+ "STOP RUN.")*)
    assertEquals(1, Frontend.compile(elseIf(100)).statements.size)
    assertRejected(elseIf(101), "IF statements nested more than 100 deep", 108)
    // Both kinds of nesting count together.
    val mixed = Seq.fill(50)(Seq("IF A = 1", "ADD 1 TO A SIZE ERROR")).flatten
    assertEquals(1, Frontend.compile(source((mixed :+ "STOP RUN.")*)).statements.size)
    assertRejected(source((mixed ++ Seq("IF A = 1", "STOP RUN."))*), "IF statements nested more than 100 deep", 108)

  /** The statement that compares has the line of its verb. A number of up to 19 digits is always readable. */
  @Test def numbersThatCannotBeRead(): Unit =
    def comparing(condition: String) = withData(
      "01  L PIC 9(20) VALUE '1111111111-111111111'.",
      "01  M PIC 9(20).",
      "01  N PIC S9(20).",
      "01  K PIC 9(19) VALUE '111111111-111111111'.",
      "01  X PIC X(20).",
      "01  B PIC 9(3).",
    )("MOVE 1 TO B", "IF", s"$condition DISPLAY 'Y'.")
    for condition <- Seq("L = 5", "5 = L", "L = B", "B < L", "L = N", "L + 1 = B", "B = 1 - L", "L IS ZERO") do
      assertRejected(
        comparing(condition),
        "comparison with item L of 20 or more digits, which can hold text",
        13,
      )
    for condition <- Seq("L = M", "L = X", "X = L", "L = '5'", "L = SPACE", "L NUMERIC", "M = 5", "N = B", "K = 5") do
      assertEquals(2, Frontend.compile(comparing(condition)).statements.size, condition)
