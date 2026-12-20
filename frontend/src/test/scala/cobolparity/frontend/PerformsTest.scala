package cobolparity.frontend

import cobolparity.frontend.Ir.{display, number, stopRun}
import cobolparity.frontend.Src.*
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** PERFORM in all its forms, and EXIT PERFORM. The corpus programs show what GnuCOBOL makes of them. */
class PerformsTest extends Checks:

  /** A program with items and the paragraphs P-1 and P-2. Its statements start at line 12. */
  private def source(lines: String*): Array[Byte] =
    withData(
      "01  A PIC 9.",
      "88  C VALUE 1.",
      "01  T PIC X.",
      "01  D PIC 9V9.",
      "01  B PIC S99.",
      "01  L PIC 9(20) VALUE '.'.",
    )((lines.map("    " + _) ++ Seq("P-1.", "P-2."))*)

  private val line = 12
  private val a = DataReference("A")
  private val b = DataReference("B")
  private val d = DataReference("D")

  private def assertReads(expected: Statement, lines: String*): Unit =
    assertEquals(expected, Frontend.compile(source(lines*)).statements.get(0))

  private def assertNot(construct: String, lines: String*): Unit =
    assertRejected(source(lines*), construct, line)

  private def once(first: Int, last: Int): Perform = perform(first, last, Once.ONCE)

  private def perform(first: Int, last: Int, loop: Loop): Perform =
    Perform(ProcedureReference(first), ProcedureReference(last), loop, line)

  private def inlined(loop: Loop, statements: Statement*): InlinePerform =
    InlinePerform(statements.asJava, loop, line)

  private def equal(item: DataReference, value: String): Condition =
    Relation(item, RelationalOperator.EQUAL, number(value))

  private def level(item: DataReference, from: Sender, by: Expression, until: Condition): Level =
    Level(
      Move(from, Seq(item).asJava, line),
      Update(Operator.ADD, by, Seq(Receiver(item, false)).asJava, SizeErrorPhrases.NONE, line),
      until,
    )

  // Ranges

  @Test def ranges(): Unit =
    assertReads(once(0, 0), "PERFORM P-1.")
    assertReads(once(1, 1), "perform p-2 DISPLAY A.")
    assertReads(once(0, 1), "PERFORM P-1 THRU P-2.")
    assertReads(once(1, 0), "PERFORM P-2 THROUGH P-1.")

  @Test def onlyDigitsCanBeANameOrACount(): Unit =
    val program = Frontend.compile(withData("01  A PIC 9.")(
      "    PERFORM 5 PERFORM 5 THRU 05 PERFORM 5 3 TIMES",
      "    PERFORM 5 TIMES CONTINUE END-PERFORM.",
      "05.",
      "5.",
    ))
    def reference(index: Int) = ProcedureReference(index)
    assertEquals(
      Seq[Statement](
        Perform(reference(1), reference(1), Once.ONCE, 7),
        Perform(reference(1), reference(0), Once.ONCE, 7),
        Perform(reference(1), reference(1), Times(number("3")), 7),
        InlinePerform(Seq[Statement](Continue(8)).asJava, Times(number("5")), 8),
      ).asJava,
      program.statements,
    )

  @Test def rangesThatAreWrong(): Unit =
    assertNot("undefined paragraph P-3", "PERFORM P-3.")
    assertNot("undefined paragraph P-3", "PERFORM P-1 THRU P-3.")
    assertNot("period as the name of a paragraph", "PERFORM P-1 THRU.")
    assertNot("PERFORM FOREVER", "PERFORM FOREVER DISPLAY A END-PERFORM.")
    assertNot("END-PERFORM", "PERFORM P-1 END-PERFORM.")
    assertNot("END-PERFORM", "PERFORM P-1 2 TIMES END-PERFORM.")

  // Loops

  @Test def times(): Unit =
    assertReads(perform(0, 0, Times(number("3"))), "PERFORM P-1 3 TIMES.")
    assertReads(perform(0, 1, Times(number("+007"))), "PERFORM P-1 THRU P-2 +007 TIMES.")
    assertReads(perform(0, 0, Times(a)), "PERFORM P-1 A TIMES.")
    assertReads(perform(0, 0, Times(number("0"))), "PERFORM P-1 0 TIMES.")
    assertReads(perform(0, 0, Times(number("9223372036854775807"))), "PERFORM P-1 9223372036854775807 TIMES.")
    // It can hold text, but GnuCOBOL makes something of every byte of a count.
    assertReads(perform(0, 0, Times(DataReference("L"))), "PERFORM P-1 L TIMES.")

  @Test def countsThatAreWrong(): Unit =
    val count = "the count of PERFORM ... TIMES"
    assertNot("PERFORM ... TIMES with a negative literal", "PERFORM P-1 -1 TIMES.")
    assertNot("PERFORM ... TIMES with decimal places", "PERFORM P-1 2.0 TIMES.")
    assertNot("PERFORM ... TIMES with a literal above 9223372036854775807", "PERFORM P-1 9223372036854775808 TIMES.")
    assertNot(s"item D with decimal places as $count", "PERFORM P-1 D TIMES.")
    assertNot(s"alphanumeric item T as $count", "PERFORM P-1 T TIMES.")
    assertNot("condition name C as a data name", "PERFORM P-1 C TIMES.")
    assertNot(s"ZERO as $count", "PERFORM P-1 ZERO TIMES.")
    assertNot(s"alphanumeric literal as $count", "PERFORM P-1 '2' TIMES.")
    assertNot("PERFORM with period where TIMES is expected", "PERFORM P-1 3.")
    assertNot("undefined data name P-2", "PERFORM P-1 P-2.")

  @Test def until(): Unit =
    assertReads(perform(0, 0, Until(false, equal(a, "1"))), "PERFORM P-1 UNTIL A = 1.")
    assertReads(perform(0, 0, Until(false, equal(a, "1"))), "PERFORM P-1 TEST BEFORE UNTIL A = 1.")
    assertReads(perform(0, 0, Until(true, equal(a, "1"))), "PERFORM P-1 WITH TEST AFTER UNTIL A = 1.")
    assertReads(inlined(Until(true, equal(a, "1")), Continue(line)), "PERFORM TEST AFTER UNTIL C CONTINUE END-PERFORM.")

  /** The parser looks at the word behind UNTIL before it reads the condition. */
  @Test def aFormulaBehindUntil(): Unit =
    val condition = equal(a, "1")
    val body = Continue(line)
    assertReads(perform(0, 0, Until(false, condition)), "PERFORM P-1 UNTIL (A = 1).")
    assertReads(perform(0, 0, Until(true, condition)), "PERFORM P-1 TEST AFTER UNTIL ((A) = 1).")
    assertReads(inlined(Until(false, condition), body), "PERFORM UNTIL (A = 1) CONTINUE END-PERFORM.")
    val choice = Choice(Seq(Branch(condition, Seq(body).asJava)).asJava, Seq().asJava, line)
    assertReads(inlined(Once.ONCE, choice), "PERFORM IF (A = 1) CONTINUE END-IF END-PERFORM.")
    val one = number("1")
    assertReads(
      perform(0, 0, Varying(false, Seq(level(a, one, one, condition), level(b, one, one, condition)).asJava)),
      "PERFORM P-1 VARYING A FROM 1 BY 1 UNTIL (A = 1)",
      "AFTER B FROM 1 BY 1 UNTIL (A = 1).",
    )

  @Test def untilInASizeErrorPhrase(): Unit =
    val loop = perform(0, 0, Until(false, equal(a, "1")))
    val otherPhrase = Continue(line + 1)
    def add(phrases: SizeErrorPhrases) =
      Update(Operator.ADD, number("1"), Seq(Receiver(a, false)).asJava, phrases, line)
    def statements(some: Statement*) = some.asJava
    val onError = add(SizeErrorPhrases(statements(loop), statements(otherPhrase)))
    assertReads(onError, "ADD 1 TO A SIZE ERROR PERFORM P-1 UNTIL A = 1", "NOT SIZE ERROR CONTINUE.")
    assertReads(onError, "ADD 1 TO A SIZE ERROR PERFORM P-1 UNTIL C", "NOT ON SIZE ERROR CONTINUE.")
    val notOnError = add(SizeErrorPhrases(statements(otherPhrase), statements(loop)))
    assertReads(notOnError, "ADD 1 TO A NOT SIZE ERROR PERFORM P-1 UNTIL A = 1", "SIZE ERROR CONTINUE.")
    assertNot("SIZE ERROR phrase without an arithmetic statement", "PERFORM P-1 UNTIL A = 1 NOT SIZE ERROR CONTINUE.")
    assertNot("SIZE where an operand is expected", "ADD 1 TO A SIZE ERROR PERFORM P-1 UNTIL A = 1 NOT SIZE.")

  @Test def untilThatIsWrong(): Unit =
    assertNot("TEST with UNTIL where BEFORE or AFTER is expected", "PERFORM P-1 TEST UNTIL A = 1.")
    assertNot("PERFORM with numeric literal where UNTIL or VARYING is expected", "PERFORM P-1 TEST AFTER 2 TIMES.")
    assertNot("PERFORM UNTIL EXIT", "PERFORM UNTIL EXIT DISPLAY A END-PERFORM.")
    assertNot("value where a condition is expected", "PERFORM P-1 UNTIL A.")

  @Test def varying(): Unit =
    val one = number("1")
    assertReads(
      perform(0, 0, Varying(false, Seq(level(a, one, one, equal(a, "5"))).asJava)),
      "PERFORM P-1 VARYING A FROM 1 BY 1 UNTIL A = 5.",
    )
    assertReads(
      perform(0, 0, Varying(true, Seq(
        level(b, a, number("-2147483648"), equal(b, "5")),
        level(a, FigurativeConstant.ZERO, d, equal(a, "1")),
        level(d, number("1.5"), number(".5"), equal(a, "1")),
        level(a, d, number("2147483647"), equal(b, "7")),
      ).asJava)),
      "PERFORM P-1 TEST AFTER VARYING B FROM A BY -2147483648",
      "UNTIL B = 5 AFTER A FROM ZEROS BY D UNTIL C",
      "AFTER D FROM 1.5 BY .5 UNTIL A = 1",
      "AFTER A FROM D BY 2147483647 UNTIL B = 7.",
    )

  @Test def varyingThatIsWrong(): Unit =
    def varying(text: String) = s"PERFORM P-1 VARYING $text."
    assertNot("alphanumeric item T as the item of PERFORM VARYING", varying("T FROM 1 BY 1 UNTIL C"))
    assertNot("numeric literal as the item of PERFORM VARYING", varying("1 FROM 1 BY 1 UNTIL C"))
    assertNot("VARYING with BY where FROM is expected", varying("A BY 1 UNTIL C"))
    assertNot("alphanumeric item T as the start of PERFORM VARYING", varying("A FROM T BY 1 UNTIL C"))
    assertNot("SPACE as the start of PERFORM VARYING", varying("A FROM SPACE BY 1 UNTIL C"))
    assertNot("PERFORM VARYING without BY", varying("A FROM 1 UNTIL C"))
    assertNot("PERFORM VARYING with BY 0", varying("A FROM 1 BY 0.0 UNTIL C"))
    assertNot("ZERO as the step of PERFORM VARYING", varying("A FROM 1 BY ZERO UNTIL C"))
    assertNot("alphanumeric item T as the step of PERFORM VARYING", varying("A FROM 1 BY T UNTIL C"))
    val digits = "PERFORM VARYING with a step whose digits are above"
    assertNot(s"$digits 2147483647", varying("A FROM 1 BY 2147483648 UNTIL C"))
    assertNot(s"$digits 2147483647", varying("A FROM 1 BY 21474836.48 UNTIL C"))
    assertNot(s"$digits 2147483648", varying("A FROM 1 BY -2147483649 UNTIL C"))
    assertNot("VARYING with period where UNTIL is expected", varying("A FROM 1 BY 1"))
    assertNot("PERFORM UNTIL EXIT", varying("A FROM 1 BY 1 UNTIL EXIT"))

  @Test def aLongItemThatCanHoldText(): Unit =
    val long = "item L of 20 or more digits, which can hold text"
    assertNot(s"calculation with $long", "PERFORM P-1 VARYING L FROM 1 BY 1 UNTIL C.")
    assertNot(s"calculation with $long", "PERFORM P-1 VARYING A FROM 1 BY L UNTIL C.")
    assertNot(s"comparison with $long", "PERFORM P-1 UNTIL L = 1.")
    assertNot(s"comparison with $long", "PERFORM VARYING A FROM 1 BY 1 UNTIL L = 1", "CONTINUE END-PERFORM.")
    assertNot(s"comparison with $long", "PERFORM IF L = 1 CONTINUE END-IF END-PERFORM.")

  /** VARYING moves the start to its item, and text with it. */
  @Test def textThatComesFromTheStart(): Unit =
    val program = withData("01  A PIC 9 VALUE '.'.", "01  L PIC 9(20).")(
      "    PERFORM P-1 VARYING L FROM A BY 1 UNTIL A = 1.", "P-1.")
    assertRejected(program, "calculation with item L of 20 or more digits, which can hold text", 8)

  // Statements inside

  @Test def inlineStatements(): Unit =
    assertReads(
      inlined(
        Once.ONCE,
        display(13, true, "X"),
        InlinePerform(Seq[Statement](stopRun(14)).asJava, Times(a), 14),
      ),
      "PERFORM", "DISPLAY 'X'", "PERFORM A TIMES STOP RUN END-PERFORM", "END-PERFORM.",
    )
    assertReads(inlined(Times(number("2")), once(0, 0)), "PERFORM 2 TIMES PERFORM P-1 END-PERFORM.")

  @Test def inlineThatIsWrong(): Unit =
    assertNot("inline PERFORM with END-PERFORM where a statement is expected", "PERFORM END-PERFORM.")
    assertNot("inline PERFORM with period where a statement is expected", "PERFORM 2 TIMES.")
    assertNot("inline PERFORM with period where END-PERFORM is expected", "PERFORM DISPLAY A.")
    assertNot("inline PERFORM with END-IF where END-PERFORM is expected", "PERFORM DISPLAY A END-IF.")
    assertNot("unknown word ANYTHING", "PERFORM 2 TIMES ANYTHING END-PERFORM.")

  @Test def deepNesting(): Unit =
    def nested(depth: Int) =
      source((Seq.fill(depth / 2)("PERFORM IF A = 1") ++ Seq.fill(depth % 2)("PERFORM") ++ Seq("DISPLAY A") ++
        Seq.fill(depth % 2)("END-PERFORM") ++ Seq.fill(depth / 2)("END-IF END-PERFORM") :+ ".")*)
    assertEquals(1, Frontend.compile(nested(100)).statements.size)
    assertRejected(nested(101), "inline PERFORM statements nested more than 100 deep", 62)

  // EXIT PERFORM

  @Test def exitPerform(): Unit =
    assertReads(
      inlined(
        Once.ONCE,
        Exit(Exit.Part.PERFORM, line),
        Exit(Exit.Part.PERFORM_CYCLE, line),
        Choice(
          Seq(Branch(equal(a, "1"), Seq[Statement](Exit(Exit.Part.PERFORM, 13)).asJava)).asJava,
          java.util.List.of(),
          13,
        ),
      ),
      "PERFORM EXIT PERFORM EXIT PERFORM CYCLE", "IF C EXIT PERFORM END-IF END-PERFORM.",
    )

  @Test def exitPerformOutside(): Unit =
    val outside = "EXIT PERFORM outside of an inline PERFORM"
    assertNot(outside, "EXIT PERFORM CYCLE.")
    assertNot(outside, "PERFORM DISPLAY A END-PERFORM EXIT PERFORM.")
    // GnuCOBOL reads it like this, too.
    assertNot(outside, "EXIT PERFORM P-1.")
