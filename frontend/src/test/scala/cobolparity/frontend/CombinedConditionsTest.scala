package cobolparity.frontend

import cobolparity.frontend.Src.withData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What a condition of several parts means. The right side of each pair has everything that was left out. */
class CombinedConditionsTest extends Checks:

  /** An IF on source line 12, with its condition on the lines behind it. */
  private def source(condition: String*): Array[Byte] =
    val items = "ABCDEF".map(name => s"01  $name PIC 9(3).")
    withData(items*)(("IF" +: condition :+ "DISPLAY 'Y'.")*)

  private def assertMeans(expected: (String, String)*): Unit =
    for (condition, meant) <- expected do assertEquals(meant, Meaning.ofFirstIf(source(condition)), condition)

  private def assertNot(condition: String, construct: String, line: Int = 13): Unit =
    assertRejected(source(condition), construct, line)

  @Test def andComesBeforeOr(): Unit =
    assertMeans(
      "A = 1 OR B = 2 AND C = 3" -> "A = 1 OR (B = 2 AND C = 3)",
      "A = 1 AND B = 2 OR C = 3" -> "(A = 1 AND B = 2) OR C = 3",
      "(A = 1 OR B = 2) AND C = 3" -> "(A = 1 OR B = 2) AND C = 3",
      "A = 1 AND (B = 2 OR C = 3)" -> "A = 1 AND (B = 2 OR C = 3)",
      "A = 1 AND B = 2 AND C = 3" -> "A = 1 AND B = 2 AND C = 3",
      "A = 1 OR (B = 2 OR C = 3)" -> "A = 1 OR B = 2 OR C = 3",
    )

  @Test def notIsForOnePart(): Unit =
    assertMeans(
      "NOT A = 1" -> "NOT A = 1",
      "NOT A = 1 AND B = 2" -> "NOT A = 1 AND B = 2",
      "NOT (A = 1 AND B = 2)" -> "NOT (A = 1 AND B = 2)",
      "A = 1 AND NOT B = 2" -> "A = 1 AND NOT B = 2",
      "NOT NOT A = 1" -> "A = 1",
      "NOT (NOT (A = 1))" -> "A = 1",
      "NOT A <> 1" -> "NOT A <> 1",
      "NOT (A NOT = 1)" -> "NOT A <> 1",
      "NOT A IS NUMERIC" -> "NOT A NUMERIC",
      "NOT (A IS NOT NUMERIC)" -> "A NUMERIC",
    )

  /** GnuCOBOL does not compile these either. */
  @Test def twoTimesNotInOneComparison(): Unit =
    assertNot("NOT A NOT = 1", "value where a condition is expected")
    assertNot("NOT A IS NOT NUMERIC", "value where a condition is expected")
    assertNot("NOT A NOT ZERO", "value where a condition is expected")
    assertNot("B = 1 AND NOT A NOT = 1", "condition where a value is expected")

  @Test def classAndSignConditions(): Unit =
    assertMeans(
      "A IS NUMERIC AND B IS POSITIVE" -> "A NUMERIC AND B > 0",
      "A NUMERIC OR B NOT NEGATIVE" -> "A NUMERIC OR NOT B < 0",
      "B = 7 AND A IS ZERO" -> "B = 7 AND A = 0",
      "A IS NOT ZERO AND B = 7" -> "NOT A = 0 AND B = 7",
      "A = ZERO AND B = 7" -> "A = 0 AND B = 7",
      "A - B ZERO" -> "(A - B) = 0",
    )

  @Test def subjectAndOperatorCanBeLeftOut(): Unit =
    assertMeans(
      "A = 5 OR 6" -> "A = 5 OR A = 6",
      "A > B AND C" -> "A > B AND A > C",
      "A > B AND < C" -> "A > B AND A < C",
      "A > 1 AND < 9 OR 0" -> "(A > 1 AND A < 9) OR A < 0",
      "A = 1 OR 2 OR 3" -> "A = 1 OR A = 2 OR A = 3",
      "A > B OR C AND D" -> "A > B OR (A > C AND A > D)",
      "A = 1 OR B = 2 OR 3" -> "A = 1 OR B = 2 OR B = 3",
      "A + 1 = B OR C" -> "(A + 1) = B OR (A + 1) = C",
      "A = 1 OR B + 2" -> "A = 1 OR A = (B + 2)",
      "1 = A OR B" -> "1 = A OR 1 = B",
      "A LESS THAN 5 OR GREATER THAN 10" -> "A < 5 OR A > 10",
    )

  /** A NOT beside an operator belongs to the operator and is carried on. Any other NOT is for one part only. */
  @Test def notWithPartsLeftOut(): Unit =
    assertMeans(
      "A NOT = 5 OR 6" -> "A <> 5 OR A <> 6",
      "NOT A = 5 OR 6" -> "NOT A = 5 OR A = 6",
      "A = 5 OR NOT 6" -> "A = 5 OR NOT A = 6",
      "A > 5 AND NOT = 7" -> "A > 5 AND A <> 7",
      "A NOT = 5 AND NOT 6" -> "A <> 5 AND NOT A <> 6",
      "A NOT = 5 AND NOT 6 AND 7" -> "A <> 5 AND NOT A <> 6 AND A <> 7",
      "NOT (A = 5 OR 6)" -> "NOT (A = 5 OR A = 6)",
      "A NOT < 5 AND NOT > 9" -> "A >= 5 AND A <= 9",
    )

  @Test def aClassConditionDoesNotChangeTheSubject(): Unit =
    assertMeans(
      "A = 5 OR B NUMERIC OR 6" -> "A = 5 OR B NUMERIC OR A = 6",
      "A = 5 OR B POSITIVE OR 6" -> "A = 5 OR B > 0 OR A = 6",
    )

  /** These follow from the order in which GnuCOBOL puts the parts together, and not from any rule for conditions. */
  @Test def partsLeftOutWithParentheses(): Unit =
    assertMeans(
      "A = (5 OR 6)" -> "A = 5 OR A = 6",
      "A > (B AND C)" -> "A > B AND A > C",
      "A = B AND (C OR D)" -> "A = B AND (A = C OR A = D)",
      "(A = B OR C) AND D" -> "(A = B OR A = C) AND A = D",
      "A = (B = C)" -> "B = C",
      "A = (B OR C = D)" -> "C = B OR C = D",
      "A = B OR (C AND D > E)" -> "A = B OR (D > C AND D > E)",
      "A NOT = (5 OR 6)" -> "A <> 5 OR A <> 6",
      "A = B OR (C > D AND E) OR F" -> "A = B OR (C > D AND C > E) OR C > F",
    )

  @Test def longConditions(): Unit =
    assertEquals(
      ("A = 0" +: Seq.fill(2000)("A = 1")).mkString(" OR "),
      Meaning.ofFirstIf(source("A = 0" +: Seq.fill(2000)("OR 1")*)),
    )

  @Test def valuesWithoutAComparison(): Unit =
    assertNot("A AND B = 1", "value where a condition is expected")
    assertNot("NOT A", "value where a condition is expected")
    assertNot("(A = 1) AND 2", "value where a condition is expected")
    assertNot("A IS NUMERIC AND 2", "value where a condition is expected")
    assertNot("A IS POSITIVE OR 2", "value where a condition is expected")
    assertNot("A = 1 OR (B = 2) OR 3", "value where a condition is expected")

  @Test def incompleteConditions(): Unit =
    assertNot("A = 1 AND", "DISPLAY where an operand is expected", 14)
    assertNot("A = 1 OR NOT", "DISPLAY where an operand is expected", 14)
    assertNot("AND A = 1", "condition that is not complete")
    assertNot("A = 1 AND OR B = 2", "condition that is not complete")
    assertNot("A NOT NOT = 1", "condition that is not complete")
    assertNot("(A = 1 OR B = 2", "DISPLAY where ) is expected", 14)

  /** GnuCOBOL compiles this. It forgets the operator, and takes it for `A = 1 AND NOT A = C`. */
  @Test def anOperatorInFrontOfNot(): Unit =
    assertNot("A = 1 AND > NOT C", "condition where a value is expected")

  /** GnuCOBOL does not compile the first three, although it compiles it with the two parts the other way round. */
  @Test def aTestForZeroCannotComeFirst(): Unit =
    assertNot("A IS ZERO AND B = 7", "test for ZERO in front of AND or OR")
    assertNot("A ZERO OR B = 7 OR C = 8", "test for ZERO in front of AND or OR")
    assertNot("(A IS ZERO) AND B = 7", "test for ZERO in front of AND or OR")
    assertMeans("B = 7 AND A IS ZERO" -> "B = 7 AND A = 0")
