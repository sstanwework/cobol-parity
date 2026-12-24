package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import cobolparity.ir.Operator.{ADD, DIVIDE, MULTIPLY, SUBTRACT}
import cobolparity.ir.SizeErrorPhrases.NONE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** COMPUTE: how its formula is cut into tokens, how it is grouped, and what is rejected in it. */
class FormulaTest extends Checks:

  /** Four numeric items and an alphanumeric one, then `statements` from source line 11. */
  private def source(statements: String*): Array[Byte] =
    withData("01  A PIC 9(3).", "01  B PIC S9(3)V9.", "01  C PIC 9(3).", "01  D PIC 9(5).", "01  X PIC X(3).")(
      statements*
    )

  private val a = DataReference("A")
  private val b = DataReference("B")
  private val c = DataReference("C")
  private val d = DataReference("D")

  extension (left: Expression)
    private def +(right: Expression): Expression = Operation(ADD, left, right)
    private def -(right: Expression): Expression = Operation(SUBTRACT, left, right)
    private def *(right: Expression): Expression = Operation(MULTIPLY, left, right)
    private def /(right: Expression): Expression = Operation(DIVIDE, left, right)
    private def unary_- : Expression = Negation(left)

  private def n(source: String): Expression = number(source)

  private def compute(formula: Expression, receivers: Receiver*) = Compute(formula, receivers.asJava, NONE, 11)

  private def assertReads(formula: String, expected: Expression): Unit =
    assertAccepted(source(s"COMPUTE A = $formula."), compute(expected, Receiver(a, false)))

  private def assertNot(formula: String, construct: String): Unit =
    assertRejected(source(s"COMPUTE A = $formula."), construct, 11)

  private def assertNotStatement(statement: String, construct: String): Unit =
    assertRejected(source(statement), construct, 11)

  // Grouping

  @Test def singleOperands(): Unit =
    assertReads("B", b)
    assertReads("5", n("5"))
    assertReads("-5.25", n("-5.25"))
    assertReads("+5", n("+5"))
    assertReads("((B))", b)

  @Test def rankAndOrder(): Unit =
    assertReads("B + C * D", b + (c * d))
    assertReads("B * C + D", (b * c) + d)
    assertReads("B - C - D", (b - c) - d)
    assertReads("B / C * D / A", ((b / c) * d) / a)
    assertReads("B - C / D + A", (b - (c / d)) + a)

  @Test def operationsOnLiteralsCanBeLeftForTheRun(): Unit =
    val program = source("COMPUTE A = (2 + 3) * B.", "IF B > 2 * 3 STOP RUN.")
    def ifGreater(limit: Expression) =
      val branch = Branch(Relation(b, RelationalOperator.GREATER, limit), List[Statement](StopRun(12)).asJava)
      Choice(List(branch).asJava, List.empty[Statement].asJava, 12)
    assertAccepted(program, compute(n("5") * b, Receiver(a, false)), ifGreater(n("6")))
    assertEquals(
      List(compute((n("2") + n("3")) * b, Receiver(a, false)), ifGreater(n("2") * n("3"))),
      Frontend.compileWithoutFolding(program).statements.asScala.toList,
    )

  @Test def parentheses(): Unit =
    assertReads("(B + C) * D", (b + c) * d)
    assertReads("B - (C - D)", b - (c - d))
    assertReads("((B + C) * (D - A)) / B", ((b + c) * (d - a)) / b)

  @Test def signsInFront(): Unit =
    assertReads("- B", -b)
    assertReads("- B * C", (-b) * c)
    assertReads("- B + C", (-b) + c)
    assertReads("B * - C * D", (b * (-c)) * d)
    assertReads("B - - C * D", b - ((-c) * d))
    assertReads("- (- B)", -(-b))
    assertReads("- -5", -n("-5"))
    assertReads("- 5", -n("5"))
    assertReads("+ B", b)
    assertReads("B * + C", b * c)

  @Test def constants(): Unit =
    assertReads("1 + 2 + B", n("3") + b)
    assertReads("B + 1 + 2", (b + n("1")) + n("2"))
    assertReads("B + 6 / 3", b + n("2"))
    assertReads("B * 6 / 3", (b * n("6")) / n("3"))
    assertReads("2 * 3 + 4 * 5 - B", n("26") - b)
    assertReads("(6) / (+ 3) / B", n("2") / b)
    assertReads("- 6 / 3", (-n("6")) / n("3"))
    assertReads("5 / 0", n("5") / n("0"))
    assertReads("0.5 + 0.5", n("1"))

  // Tokens

  @Test def spacesCanBeLeftOut(): Unit =
    assertReads("B*C", b * c)
    assertReads("B/C", b / c)
    assertReads("B+C", b + c)
    assertReads("B +C", b + c)
    assertReads("B -C", b - c)
    assertReads("(B)-(C)", b - c)
    assertReads("(B)-C", b - c)
    assertReads("B*-C", b * (-c))
    assertReads("B+-C", b + (-c))
    assertReads("5+C", n("5") + c)
    assertReads("1.5*C", n("1.5") * c)
    assertReads("1.5+C", n("1.5") + c)
    assertReads("B*(5+C)", b * (n("5") + c))
    assertReads("(1.5)/C", n("1.5") / c)
    assertReads("-(C)", -c)
    assertReads("( B * ( C + 1 ) )", b * (c + n("1")))

  @Test def aSignWithADigitBehindItOpensALiteral(): Unit =
    assertReads("B*-5", b * n("-5"))
    assertReads("B - -5", b - n("-5"))
    assertReads("-+5", -n("+5"))
    assertReads("(-.5)", n("-.5"))
    for formula <- Seq("B +5", "B -5", "B+5", "(B)-5", "5+5", "B+.5", "B 5") do
      assertNot(formula, "numeric literal where an operator is expected")

  @Test def decimalPoints(): Unit =
    assertReads("B*.5", b * n(".5"))
    assertReads("B/.5", b / n(".5"))
    assertReads("(.5)", n(".5"))
    assertNot("B.5", "period not followed by a space")
    assertNot("5.*C", "period not followed by a space")
    assertAccepted(source("COMPUTE A=.5."), compute(n(".5"), Receiver(a, false)))

  @Test def receivers(): Unit =
    assertAccepted(source("COMPUTE A=B."), compute(b, Receiver(a, false)))
    assertAccepted(
      source("COMPUTE A B ROUNDED C=D."),
      compute(d, Receiver(a, false), Receiver(b, true), Receiver(c, false)),
    )
    assertAccepted(source("COMPUTE A=-5."), compute(n("-5"), Receiver(a, false)))
    assertAccepted(source("COMPUTE A ROUNDED=(B)."), compute(b, Receiver(a, true)))

  @Test def overSeveralLines(): Unit =
    assertAccepted(source("COMPUTE", "A", "=", "B", "*", "-5."), compute(b * n("-5"), Receiver(a, false)))

  @Test def afterTheFormulaNumbersAreReadAsBefore(): Unit =
    assertAccepted(
      source("COMPUTE A = B DISPLAY -5 DISPLAY 5."),
      compute(b, Receiver(a, false)),
      Ir.displayNumber(11, "-5"),
      Ir.displayNumber(11, "5"),
    )
    assertNotStatement("COMPUTE A = B DISPLAY (5).", "parenthesis")
    assertNotStatement("COMPUTE A = B DISPLAY 5+5.", "numeric literal not followed by a space or period")

  @Test def phrasesAndEndWord(): Unit =
    val phrases = SizeErrorPhrases(Seq[Statement](StopRun(11)).asJava, java.util.List.of())
    val result = Compute(b, Seq(Receiver(a, false)).asJava, phrases, 11)
    assertAccepted(source("COMPUTE A = B ON SIZE ERROR STOP RUN END-COMPUTE."), result)
    assertAccepted(source("COMPUTE A = B END-COMPUTE."), compute(b, Receiver(a, false)))

  // Rejected

  @Test def featuresOutsideTheSubset(): Unit =
    assertNot("B ** 2", "exponentiation (**)")
    assertNot("B**2", "exponentiation (**)")
    assertNot("ZERO", "figurative constant ZERO in COMPUTE")
    assertNot("B + ZEROS", "figurative constant ZEROS in COMPUTE")
    assertNot("FUNCTION PI", "FUNCTION as operand of COMPUTE")
    assertNot("LENGTH OF B", "LENGTH as operand of COMPUTE")
    assertNot("RETURN-CODE", "RETURN-CODE as operand of COMPUTE")
    assertNot("B, C", "separator comma")
    assertNot("B *> note", "inline comment (*>)")
    assertNotStatement("COMPUTE A EQUAL B.", "COMPUTE with EQUAL where = is expected")
    assertNotStatement("COMPUTE A EQUALS B.", "COMPUTE with EQUALS where = is expected")
    assertNotStatement("COMPUTE A ROUNDED MODE IS TRUNCATION = B.", "ROUNDED MODE")

  @Test def aHyphenDirectlyBehindAnOperand(): Unit =
    assertNot("B- 1", "word ending in a hyphen (B-)")
    assertNot("B-(C)", "word ending in a hyphen (B-)")
    assertNot("5- C", "word ending in a hyphen (5-)")
    assertNot("1.5-C", "numeric literal not followed by a space or period")
    assertNot("B-C", "undefined data name B-C")

  @Test def formulasGnuCobolRefuses(): Unit =
    assertNot("", "period as operand of COMPUTE")
    assertNot("B +", "period as operand of COMPUTE")
    assertNot("* B", "'*' as operand of COMPUTE")
    assertNot("B * / C", "'/' as operand of COMPUTE")
    assertNot("- - B", "'-' as operand of COMPUTE")
    assertNot("- + B", "'+' as operand of COMPUTE")
    assertNot("()", "parenthesis as operand of COMPUTE")
    assertNot("(B", "period where ) is expected")
    assertNot("(B C)", "C where ) is expected")
    assertNot("B)", "parenthesis where an operator is expected")
    assertNot("(B)(C)", "parenthesis where an operator is expected")
    assertNot("B (1)", "parenthesis where an operator is expected")
    assertNot("B = C", "'=' where an operator is expected")
    assertNot("= B", "'=' as operand of COMPUTE")
    assertNot("B C", "unknown word C")
    assertNot("'5'", "alphanumeric literal as operand of COMPUTE")
    assertNot("X", "alphanumeric item X as operand of COMPUTE")
    assertNot("E", "undefined data name E")
    assertNotStatement("COMPUTE X = B.", "alphanumeric item X as receiver of COMPUTE")
    assertNotStatement("COMPUTE 5 = B.", "numeric literal as receiver of COMPUTE")
    assertNotStatement("COMPUTE = B.", "'=' as receiver of COMPUTE")
    assertNotStatement("COMPUTE A.", "COMPUTE with period where = is expected")
    assertNotStatement("COMPUTE A + B = C.", "COMPUTE with '+' where = is expected")

  /** COMPUTE A = `front` as often as it is asked for, then `middle`, then `back`. Each part is a line. */
  private def nested(times: Int, front: String, middle: String, back: String): Array[Byte] =
    source((Seq("COMPUTE A =") ++ Seq.fill(times)(front) ++ Seq(middle) ++ Seq.fill(times)(back) ++ Seq("."))*)

  @Test def deepParentheses(): Unit =
    assertAccepted(nested(100, "(", "B", ")"), compute(b, Receiver(a, false)))
    assertRejected(nested(101, "(", "B", ")"), "parentheses nested more than 100 deep", 112)
    assertEquals(1, Frontend.compile(nested(100, "(", "B", "+ 1 )")).statements.size)

  /** GnuCOBOL compiles each of these with the smaller number and gives up with the larger one. */
  @Test def intermediateResults(): Unit =
    for (front, middle, back, most) <- Seq(
        ("D + (", "D", ")", 30), ("D + (", "5", ")", 31), ("- (", "B", ")", 30), ("D + (", "- D", ")", 29),
        ("D * (", "D", "+ 1 )", 30),
      )
    do
      assertEquals(1, Frontend.compile(nested(most, front, middle, back)).statements.size)
      assertRejected(
        nested(most + 1, front, middle, back),
        "expression that needs more than 31 intermediate results at once",
        12,
      )

  @Test def aLongFormulaDoesNotNeedADeepStack(): Unit =
    val lines = "COMPUTE A = B" +: Seq.fill(20_000)("+ C * 2 - 1") :+ "."
    assertEquals(1, Frontend.compile(source(lines*)).statements.size)
