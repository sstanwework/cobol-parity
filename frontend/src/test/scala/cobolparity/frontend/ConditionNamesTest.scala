package cobolparity.frontend

import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** Level 88: what the names ask in a condition, and what SET moves. */
class ConditionNamesTest extends Checks:

  /** Two items with a level 88 entry behind each, on source lines 5 to 8, and `statement` on line 10. */
  private def source(values: String, statement: String = "IF N DISPLAY 'Y'."): Array[Byte] =
    withData("01  A PIC 9(3).", s"    88 N $values.", "01  X PIC X(3).", "    88 M VALUE 'AB' '1' THRU '5' FALSE 'Z'.")(
      statement
    )

  private def assertMeans(expected: (String, String)*): Unit =
    for (values, meant) <- expected do assertEquals(meant, Meaning.ofFirstIf(source(values)), values)

  private def assertNotDeclared(values: String, construct: String): Unit =
    assertRejected(source(values), construct, 6)

  private def assertNot(statement: String, construct: String): Unit =
    assertRejected(source("VALUE 5", statement), construct, 10)

  @Test def values(): Unit =
    assertMeans(
      "VALUE 5" -> "A = 5",
      "VALUE IS 5" -> "A = 5",
      "VALUES ARE 1 2" -> "A = 1 OR A = 2",
      "VALUE ARE 1" -> "A = 1",
      "VALUES 1 THRU 5" -> "A >= 1 AND A <= 5",
      "VALUES 1 THROUGH 5 7" -> "(A >= 1 AND A <= 5) OR A = 7",
      "VALUE ZERO" -> "A = 0",
      "VALUE '005' 'AB'" -> "A = '005' OR A = 'AB'",
      "VALUE SPACE THRU 5" -> "A >= ' ' AND A <= 5",
      "VALUE 5 FALSE 6" -> "A = 5",
    )

  /** The compiler settles the same comparisons as in other conditions. */
  @Test def valuesThatAreTooLong(): Unit =
    assertMeans(
      "VALUE 1000" -> "FALSE",
      "VALUE 5 THRU 1000" -> "A >= 5 AND TRUE",
      "VALUE -1000 THRU 5" -> "FALSE AND A <= 5",
    )

  private def meaning(condition: String): String =
    Meaning.ofFirstIf(source("VALUE 5", s"IF $condition DISPLAY 'Y'."))

  /** A condition name is a condition, and does not change the subject for what is left out behind it. */
  @Test def namesAmongOtherConditions(): Unit =
    val m = "(X = 'AB' OR (X >= '1' AND X <= '5'))"
    for (condition, meant) <- Seq(
        "n" -> "A = 5",
        "(N)" -> "A = 5",
        "NOT N" -> "NOT A = 5",
        "N AND M" -> s"A = 5 AND $m",
        "NOT M" -> s"NOT $m",
        "A > 1 AND N AND < 9" -> "A > 1 AND A = 5 AND A < 9",
        "X = 'A' OR N OR 'B'" -> "X = 'A' OR A = 5 OR X = 'B'",
        "X = (N)" -> "A = 5",
        "X = NOT N" -> "NOT A = 5",
      )
    do assertEquals(meant, meaning(condition), condition)

  /** Only the one with OR behind the operator compiles with GnuCOBOL. */
  @Test def namesWhereAValueIsExpected(): Unit =
    assertNot("IF A = N DISPLAY 'Y'.", "condition name N where a value is expected")
    assertNot("IF N = A DISPLAY 'Y'.", "condition where a value is expected")
    assertNot("IF (N) = A DISPLAY 'Y'.", "condition where a value is expected")
    assertNot("IF A = 1 OR = N DISPLAY 'Y'.", "condition where a value is expected")
    assertNot("IF N + 1 = A DISPLAY 'Y'.", "condition in an expression")
    assertNot("IF - N DISPLAY 'Y'.", "condition in an expression")
    assertNot("IF N OR 1 DISPLAY 'Y'.", "value where a condition is expected")
    assertNot("IF N IS NUMERIC DISPLAY 'Y'.", "class or sign condition without an operand in front")
    assertNot("IF N ZERO DISPLAY 'Y'.", "class or sign condition without an operand in front")
    assertNot("DISPLAY N.", "condition name N as a data name")
    assertNot("MOVE 1 TO N.", "condition name N as a data name")
    assertNot("ADD 1 TO N.", "condition name N as a data name")

  @Test def descriptionsOutsideTheSubset(): Unit =
    assertNotDeclared("PIC 9", "condition name N with PIC where VALUE is expected")
    assertNotDeclared("VALUE", "VALUE followed by period")
    assertNotDeclared("VALUE IS ARE 1", "VALUE followed by ARE")
    assertNotDeclared("VALUE SPACE", "VALUE SPACE for numeric item A")
    assertNotDeclared("VALUE ALL 'A'", "ALL literal in VALUE")
    assertNotDeclared("VALUE LOW-VALUE", "figurative constant LOW-VALUE in VALUE")
    assertNotDeclared("VALUE 1 THRU", "VALUE followed by period")
    assertNotDeclared("VALUE 1 THRU 2 THRU 3", "THRU behind the values of condition name N")
    assertNotDeclared("VALUE 1 OR 2", "OR behind the values of condition name N")
    assertNotDeclared("VALUE 1 FALSE 2 3", "numeric literal behind the values of condition name N")
    assertNotDeclared("VALUE 1 WHEN FALSE 2", "FALSE where SET is expected")
    assertNotDeclared("VALUE 1 WHEN SET FALSE 2", "FALSE where TO is expected")

  @Test def names(): Unit =
    def described(data: String*) = withData(data*)("DISPLAY 'Y'.")
    assertRejected(described("88  N VALUE 5."), "level 88 without an item in front", 5)
    assertRejected(described("01  A PIC 9.", "88  N VALUE 5.", "88  N VALUE 5."), "second condition name named N", 7)
    assertRejected(described("01  A PIC 9.", "88  FILLER VALUE 5."), "FILLER item", 6)
    assertRejected(described("01  A PIC 9.", "88  VALUE 5."), "item without a name", 6)
    assertRejected(described("01  A PIC 9.", "88  N VALUE 5"), "PROCEDURE behind the values of condition name N", 7)

  /** A condition name is qualified by its item, so it can share its name with an item, as in GnuCOBOL. */
  @Test def qualifiedNames(): Unit =
    assertEquals("A = 5", Meaning.ofFirstIf(source("VALUE 5", "IF N OF A DISPLAY 'Y'.")))
    assertEquals("A = 5", Meaning.ofFirstIf(source("VALUE 5", "IF N IN A DISPLAY 'Y'.")))
    assertNot("IF N OF X DISPLAY 'Y'.", "undefined data name N OF X")
    def sameName(statement: String) = withData("01  A PIC 9.", "88  A VALUE 5.")(statement)
    assertEquals("A = 5", Meaning.ofFirstIf(sameName("IF A OF A DISPLAY 'Y'.")))
    assertRejected(sameName("IF A DISPLAY 'Y'."), "ambiguous data name A", 8)
    assertRejected(sameName("DISPLAY A."), "ambiguous data name A", 8)
    def itemToo(statement: String) = withData("01  A PIC 9.", "88  N VALUE 5.", "01  N PIC 9.")(statement)
    assertEquals("A = 5", Meaning.ofFirstIf(itemToo("IF N OF A DISPLAY 'Y'.")))
    assertRejected(itemToo("IF N DISPLAY 'Y'."), "ambiguous data name N", 9)
    assertRejected(itemToo("DISPLAY N OF A."), "condition name N as a data name", 9)

  // SET

  private def move(value: Sender, item: String): Move = Move(value, List(DataReference(item)).asJava, 10)

  private def assertSets(values: String, statement: String)(moves: Move*): Unit =
    assertAccepted(source(values, statement), moves*)

  @Test def setMovesAValue(): Unit =
    val ab = AlphanumericLiteral("AB")
    val z = AlphanumericLiteral("Z")
    assertSets("VALUE 5", "SET N TO TRUE.")(move(Ir.number("5"), "A"))
    assertSets("VALUES 7 THRU 9 2", "SET N TO TRUE.")(move(Ir.number("7"), "A"))
    assertSets("VALUE 5 FALSE IS 6", "SET N TO FALSE.")(move(Ir.number("6"), "A"))
    assertSets("VALUE 5 WHEN SET TO FALSE ZERO", "SET N TO FALSE.")(move(FigurativeConstant.ZERO, "A"))
    assertSets("VALUE 5", "SET M N M TO TRUE.")(move(ab, "X"), move(Ir.number("5"), "A"), move(ab, "X"))
    assertSets("VALUE 5", "SET N TO TRUE M TO FALSE.")(move(Ir.number("5"), "A"), move(z, "X"))
    assertSets("VALUE 5", "SET N OF A TO TRUE.")(move(Ir.number("5"), "A"))

  @Test def setOutsideTheSubset(): Unit =
    assertNot("SET A TO 5.", "SET of item A")
    assertNot("SET N A TO TRUE.", "SET of item A")
    assertNot("SET Q TO TRUE.", "undefined data name Q")
    assertNot("SET ADDRESS OF A TO NULL.", "SET with ADDRESS where a condition name is expected")
    assertNot("SET TO TRUE.", "SET with TO where a condition name is expected")
    assertNot("SET N UP BY 1.", "SET with UP where a condition name is expected")
    assertNot("SET N TO 5.", "SET ... TO numeric literal where TRUE or FALSE is expected")
    assertNot("SET N TO TRUE TRUE.", "unknown word TRUE")
    assertNot("SET N TO FALSE.", "SET of N TO FALSE without a FALSE value")
    assertNot("SET N OF X TO TRUE.", "undefined data name N OF X")

  /** GnuCOBOL does not compile these MOVEs either. */
  @Test def setOfAValueThatCannotBeMoved(): Unit =
    assertRejected(
      source("VALUE SPACE THRU 5", "SET N TO TRUE."),
      "SET of N, which is a MOVE of SPACE to numeric item A",
      10,
    )
    assertRejected(
      withData("01  X PIC X.", "    88 N VALUE 1.5.")("SET N TO TRUE."),
      "SET of N, which is a MOVE of a number with decimal places to alphanumeric item X",
      8,
    )
