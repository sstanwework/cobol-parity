package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** The arithmetic statements: their grammar, their IR, and what is rejected in them. */
class ArithmeticTest extends Checks:

  /** Four numeric items and an alphanumeric one, then `statements` from source line 11. */
  private def source(statements: String*): Array[Byte] =
    withData("01  A PIC 9(3).", "01  B PIC S9(3)V9.", "01  C PIC 9(3).", "01  D PIC 9(5).", "01  X PIC X(3).")(
      statements*
    )

  private def a = DataReference("A")
  private def b = DataReference("B")
  private def c = DataReference("C")
  private def d = DataReference("D")

  private def plus(left: Expression, right: Expression) = Operation(Operator.ADD, left, right)
  private def minus(left: Expression, right: Expression) = Operation(Operator.SUBTRACT, left, right)

  /** The receivers named in `names`, where a name with an R behind it is rounded: `A BR`. */
  private def receivers(names: String): java.util.List[Receiver] =
    names.split(' ').map(n => Receiver(DataReference(n.take(1)), n.endsWith("R"))).toSeq.asJava

  private def assertUpdates(statement: String, operator: Operator, operand: Expression, names: String): Unit =
    assertAccepted(source(statement), Update(operator, operand, receivers(names), 11))

  private def assertComputes(statement: String, expression: Expression, names: String): Unit =
    assertAccepted(source(statement), Compute(expression, receivers(names), 11))

  private def assertNot(statement: String, construct: String): Unit = assertRejected(source(statement), construct, 11)

  // ADD and SUBTRACT

  @Test def addTo(): Unit =
    assertUpdates("ADD A TO B.", Operator.ADD, a, "B")
    assertUpdates("ADD 1.50 TO B.", Operator.ADD, number("1.50"), "B")
    assertUpdates("ADD A B C TO D.", Operator.ADD, plus(plus(a, b), c), "D")
    assertUpdates("ADD A TO A B ROUNDED C D ROUNDED.", Operator.ADD, a, "A BR C DR")

  @Test def addGiving(): Unit =
    assertComputes("ADD A B GIVING C.", plus(a, b), "C")
    assertComputes("ADD A TO B GIVING C.", plus(b, a), "C")
    assertComputes("ADD A B TO C GIVING D ROUNDED A.", plus(c, plus(a, b)), "DR A")
    assertComputes("ADD A GIVING C.", a, "C")
    assertComputes("ADD A TO 5 GIVING C.", plus(number("5"), a), "C")

  @Test def subtractFrom(): Unit =
    assertUpdates("SUBTRACT A FROM B.", Operator.SUBTRACT, a, "B")
    assertUpdates("SUBTRACT A -2 FROM B C ROUNDED.", Operator.SUBTRACT, plus(a, number("-2")), "B CR")

  @Test def subtractGiving(): Unit =
    assertComputes("SUBTRACT A FROM B GIVING C.", minus(b, a), "C")
    assertComputes("SUBTRACT A B FROM C GIVING D ROUNDED.", minus(c, plus(a, b)), "DR")
    assertComputes("SUBTRACT A FROM 5 GIVING C.", minus(number("5"), a), "C")

  @Test def constantsAreAddedUpFromTheLeft(): Unit =
    assertUpdates("ADD 1 2 A TO B.", Operator.ADD, plus(number("3"), a), "B")
    assertUpdates("ADD A 1 2 TO B.", Operator.ADD, plus(plus(a, number("1")), number("2")), "B")
    assertUpdates("SUBTRACT 1.5 0.5 FROM B.", Operator.SUBTRACT, number("2"), "B")
    assertComputes("ADD 1.5 TO 2 GIVING B.", number("3.5"), "B")
    assertComputes("SUBTRACT 1 2 FROM 10 GIVING B.", number("7"), "B")

  @Test def overSeveralLinesAndInTheMiddleOfASentence(): Unit =
    assertAccepted(
      source("    ADD", "      A", "      TO B", "      C SUBTRACT A FROM", "      B ROUNDED STOP RUN."),
      Update(Operator.ADD, a, receivers("B C"), 11),
      Update(Operator.SUBTRACT, a, receivers("BR"), 14),
      StopRun(15),
    )

  @Test def operandsOutsideTheSubset(): Unit =
    assertNot("ADD X TO A.", "alphanumeric item X as operand of ADD")
    assertNot("ADD \"1\" TO A.", "alphanumeric literal as operand of ADD")
    assertNot("ADD A \"1\" TO A.", "alphanumeric literal as operand of ADD")
    assertNot("ADD ZERO TO A.", "figurative constant ZERO in ADD")
    assertNot("ADD A ZEROS TO A.", "figurative constant ZEROS in ADD")
    assertNot("SUBTRACT SPACE FROM A.", "figurative constant SPACE in SUBTRACT")
    assertNot("ADD CORRESPONDING A TO B.", "ADD CORRESPONDING")
    assertNot("SUBTRACT CORR A FROM B.", "SUBTRACT CORRESPONDING")
    assertNot("ADD TO A.", "TO as operand of ADD")
    assertNot("ADD.", "period as operand of ADD")
    assertNot("ADD FUNCTION PI TO A.", "FUNCTION as operand of ADD")
    assertNot("ADD LENGTH OF A TO A.", "LENGTH as operand of ADD")
    assertNot("ADD RETURN-CODE TO A.", "RETURN-CODE as operand of ADD")
    assertNot("ADD E TO A.", "undefined data name E")
    assertNot("ADD A OF B TO B.", "qualified data name (OF)")
    assertNot("ADD A, B TO C.", "separator comma")

  @Test def receiversOutsideTheSubset(): Unit =
    assertNot("ADD A TO X.", "alphanumeric item X as receiver of ADD")
    assertNot("ADD A B GIVING X.", "alphanumeric item X as receiver of ADD")
    assertNot("ADD A TO 5.", "numeric literal as receiver of ADD")
    assertNot("SUBTRACT A FROM 5 B.", "numeric literal as receiver of SUBTRACT")
    assertNot("ADD A TO.", "period as receiver of ADD")
    assertNot("ADD A B GIVING.", "period as receiver of ADD")
    assertNot("ADD A TO B GIVING 5.", "numeric literal as receiver of ADD")
    assertNot("ADD A TO RETURN-CODE.", "RETURN-CODE as receiver of ADD")
    assertNot("ADD A TO B ROUNDED MODE IS TRUNCATION.", "ROUNDED MODE")
    assertNot("ADD A TO B ROUNDED ROUNDED.", "unknown word ROUNDED")

  @Test def formsGnuCobolRefuses(): Unit =
    assertNot("ADD A TO B C GIVING D.", "GIVING after the receivers of ADD")
    assertNot("ADD A TO B ROUNDED GIVING D.", "GIVING after the receivers of ADD")
    assertNot("SUBTRACT A FROM B C GIVING D.", "GIVING after the receivers of SUBTRACT")
    assertNot("SUBTRACT A B GIVING C.", "SUBTRACT with GIVING where FROM is expected")
    assertNot("ADD A B.", "ADD with period where TO is expected")
    assertNot("ADD A FROM B.", "ADD with FROM where TO is expected")
    assertNot("SUBTRACT A TO B.", "SUBTRACT with TO where FROM is expected")

  @Test def sizeErrorPhrases(): Unit =
    assertNot("ADD A TO B ON SIZE ERROR STOP RUN.", "SIZE ERROR phrase of ADD")
    assertNot("SUBTRACT A FROM B GIVING C SIZE ERROR STOP RUN.", "SIZE ERROR phrase of SUBTRACT")
    assertNot("ADD A TO B NOT ON SIZE ERROR STOP RUN.", "SIZE ERROR phrase of ADD")
    assertNot("ADD A TO B END-ADD.", "END-ADD")
