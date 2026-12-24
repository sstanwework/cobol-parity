package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** MOVE: its grammar, its IR, and the pairings that GnuCOBOL does not compile. */
class MoveTest extends Checks:

  /** Three items of each category, then `statements` from source line 13. */
  private def source(statements: String*): Array[Byte] =
    withData(
      "01  A PIC X(3).", "01  B PIC X(3).", "01  N PIC 9(3).", "01  M PIC 9(5).", "01  S PIC S9(3).", "01  V PIC 9V9.",
      "01  W PIC 9V.",
    )(statements*)

  private def assertMoves(statement: String, sender: Sender, receivers: String*): Unit =
    assertAccepted(source(statement), Move(sender, receivers.map(DataReference(_)).asJava, 13))

  private def assertNotMoved(statement: String, construct: String): Unit = assertRejected(source(statement), construct, 13)

  @Test def senders(): Unit =
    assertMoves("MOVE \"x\" TO A.", AlphanumericLiteral("x"), "A")
    assertMoves("MOVE -5 TO S.", number("-5"), "S")
    assertMoves("MOVE 1.5 TO V.", number("1.5"), "V")
    assertMoves("MOVE b TO A.", DataReference("B"), "A")
    for word <- Seq("SPACE", "spaces") do assertMoves(s"MOVE $word TO A.", FigurativeConstant.SPACE, "A")
    for word <- Seq("ZERO", "ZEROS", "zeroes") do assertMoves(s"MOVE $word TO N.", FigurativeConstant.ZERO, "N")

  @Test def receivers(): Unit =
    assertMoves("MOVE A TO B N S A A.", DataReference("A"), "B", "N", "S", "A", "A")

  @Test def everyCategoryMovesToEveryOther(): Unit =
    for sender <- Seq("A", "N", "S"); receiver <- Seq("B", "M", "S", "V") do
      assertMoves(s"MOVE $sender TO $receiver.", DataReference(sender), receiver)

  @Test def overSeveralLinesAndInTheMiddleOfASentence(): Unit =
    assertAccepted(
      source("    MOVE", "      A", "      TO B", "        N MOVE N", "      TO M STOP RUN."),
      Move(DataReference("A"), Seq(DataReference("B"), DataReference("N")).asJava, 13),
      Move(DataReference("N"), Seq(DataReference("M")).asJava, 16),
      StopRun(17),
    )

  @Test def pairingsGnuCobolRefuses(): Unit =
    val decimalToText = "MOVE of a number with decimal places to alphanumeric item A"
    assertNotMoved("MOVE SPACE TO N.", "MOVE of SPACE to numeric item N")
    assertNotMoved("MOVE SPACES TO A V.", "MOVE of SPACE to numeric item V")
    assertNotMoved("MOVE 1.5 TO A.", decimalToText)
    assertNotMoved("MOVE 1.0 TO N A.", decimalToText)
    assertNotMoved("MOVE V TO A.", decimalToText)
    assertRejected(source("    MOVE V", "      TO N", "         A."), decimalToText, 15)
    assertMoves("MOVE W TO A.", DataReference("W"), "A")

  @Test def sendersOutsideTheSubset(): Unit =
    assertNotMoved("MOVE ALL \"x\" TO A.", "ALL literal in MOVE")
    assertNotMoved("MOVE QUOTES TO A.", "figurative constant QUOTES in MOVE")
    assertNotMoved("MOVE HIGH-VALUE TO A.", "figurative constant HIGH-VALUE in MOVE")
    assertNotMoved("MOVE CORRESPONDING A TO B.", "MOVE CORRESPONDING")
    assertNotMoved("MOVE CORR A TO B.", "MOVE CORRESPONDING")
    assertNotMoved("MOVE LENGTH OF A TO N.", "LENGTH as sender of MOVE")
    assertNotMoved("MOVE FUNCTION PI TO N.", "FUNCTION as sender of MOVE")
    assertNotMoved("MOVE RETURN-CODE TO N.", "RETURN-CODE as sender of MOVE")
    assertNotMoved("MOVE TO A.", "TO as sender of MOVE")
    assertNotMoved("MOVE.", "period as sender of MOVE")
    assertNotMoved("MOVE X TO A.", "undefined data name X")
    assertNotMoved("MOVE A OF B TO B.", "undefined data name A OF B")
    assertNotMoved("MOVE A (1:1) TO B.", "parenthesis")

  @Test def receiversOutsideTheSubset(): Unit =
    assertNotMoved("MOVE A TO.", "period as receiver of MOVE")
    assertNotMoved("MOVE A TO \"x\".", "alphanumeric literal as receiver of MOVE")
    assertNotMoved("MOVE A TO 5.", "numeric literal as receiver of MOVE")
    assertNotMoved("MOVE A TO ZERO.", "ZERO as receiver of MOVE")
    assertNotMoved("MOVE A TO X.", "undefined data name X")
    assertNotMoved("MOVE A TO B X.", "undefined data name X")
    assertNotMoved("MOVE A TO B IN A.", "undefined data name B IN A")
    assertNotMoved("MOVE A TO B, N.", "separator comma")
    assertNotMoved("MOVE A TO B END-MOVE.", "undefined data name END-MOVE")

  @Test def aMissingTo(): Unit =
    assertNotMoved("MOVE A B.", "MOVE with B where TO is expected")
    assertNotMoved("MOVE A.", "MOVE with period where TO is expected")
    assertNotMoved("MOVE A TO B TO N.", "unknown word TO")
