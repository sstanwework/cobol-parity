package cobolparity.frontend

import cobolparity.frontend.Src.withData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What single conditions compare, and which are rejected. */
class ConditionsTest extends Checks:

  /** An IF with this condition on source line 12. */
  private def source(condition: String): Array[Byte] =
    val items = Seq(
      "01  A PIC 9(3).", "01  B PIC S9(3)V9.", "01  C PIC 9(3).", "01  X PIC X(3).", "01  Y PIC X.",
      "01  L PIC 9(20).",
    )
    withData(items*)(s"IF $condition", "DISPLAY 'Y'.")

  private def assertMeans(expected: (String, String)*): Unit =
    for (condition, meant) <- expected do assertEquals(meant, Meaning.ofFirstIf(source(condition)), condition)

  private def assertNot(condition: String, construct: String, line: Int = 12): Unit =
    assertRejected(source(condition), construct, line)

  @Test def operators(): Unit =
    assertMeans(
      "A = C" -> "A = C",
      "A < C" -> "A < C",
      "A > C" -> "A > C",
      "A <= C" -> "A <= C",
      "A >= C" -> "A >= C",
      "A <> C" -> "A <> C",
      "A EQUAL C" -> "A = C",
      "A EQUALS TO C" -> "A = C",
      "A LESS C" -> "A < C",
      "A LESS THAN C" -> "A < C",
      "A GREATER THAN C" -> "A > C",
      "A LESS THAN OR EQUAL TO C" -> "A <= C",
      "A LESS OR EQUALS C" -> "A <= C",
      "A LESS OR = C" -> "A <= C",
      "A GREATER THAN OR EQUAL C" -> "A >= C",
      "A < OR EQUAL TO C" -> "A <= C",
      "A < OR = C" -> "A <= C",
      "A > OR EQUALS C" -> "A >= C",
    )

  @Test def isAndNot(): Unit =
    assertMeans(
      "A IS = C" -> "A = C",
      "A NOT = C" -> "A <> C",
      "A IS NOT = C" -> "A <> C",
      "A NOT IS = C" -> "A <> C",
      "A NOT <> C" -> "A = C",
      "A NOT < C" -> "A >= C",
      "A IS NOT > C" -> "A <= C",
      "A NOT <= C" -> "A > C",
      "A NOT >= C" -> "A < C",
      "A IS NOT EQUAL TO C" -> "A <> C",
      "A NOT GREATER THAN OR EQUAL TO C" -> "A < C",
    )

  @Test def operatorsNeedNoSpaces(): Unit =
    assertMeans(
      "A=C" -> "A = C",
      "A<>-5" -> "A <> -5",
      "A>=+5" -> "A >= +5",
      "A>.5" -> "A > .5",
      "5<A" -> "5 < A",
      "X='AB'" -> "X = 'AB'",
      "'AB'=X" -> "'AB' = X",
      "(A)=(5)" -> "A = 5",
      "A*2=C" -> "(A * 2) = C",
    )

  /** GnuCOBOL does not compile any of these either. */
  @Test def spellingsThatAreNoOperators(): Unit =
    assertNot("A = TO C", "TO where an operand is expected")
    assertNot("A > THAN C", "THAN where an operand is expected")
    assertNot("A > = C", "condition that is not complete")
    assertNot("A =< C", "condition that is not complete")
    assertNot("A < > C", "condition that is not complete")
    assertNot("A NOT > OR = C", "NOT > OR")
    assertNot("A NOT GREATER THAN OR = C", "NOT GREATER OR =")
    assertNot("A IS NOT LESS OR = C", "NOT LESS OR =")
    assertNot("A > OR = TO C", "TO where an operand is expected")
    assertNot("A > OR C", "OR followed by C in a comparison")
    assertNot("A IS C", "IS followed by C")
    assertNot("A IS IS = C", "IS followed by IS")
    assertNot("A IS NOT IS = C", "IS followed by IS")
    assertNot("A = IS C", "IS followed by C")

  /** GnuCOBOL takes GREATER THAN for one word, but only if a space follows. The same goes for what ends in EQUAL TO. */
  @Test def someOperatorsNeedASpaceBehindThem(): Unit =
    assertMeans(
      "A EQUAL TO(C)" -> "A = C",
      "A GREATER(C)" -> "A > C",
      "A NOT LESS+5" -> "A >= +5",
      "A GREATER THAN OR EQUAL(C)" -> "A >= C",
      "A > OR EQUAL TO(C)" -> "A >= C",
      "A LESS THAN OR =(C)" -> "A <= C",
    )
    assertNot("A GREATER THAN(C)", "GREATER THAN without a space behind it")
    assertNot("A LESS THAN+5", "LESS THAN without a space behind it")
    assertNot("A GREATER OR EQUALS TO(C)", "OR EQUAL TO without a space behind it")
    assertNot("A LESS THAN OR EQUAL TO+5", "OR EQUAL TO without a space behind it")
    assertNot("A NOT LESS OR EQUAL(C)", "NOT LESS OR EQUAL without a space behind it")

  @Test def numbersAndTextsStayAsTheyAre(): Unit =
    assertMeans(
      "A = X" -> "A = X",
      "X = A" -> "X = A",
      "A = '005'" -> "A = '005'",
      "X = 'ABCDE'" -> "X = 'ABCDE'",
      "B = 5.5" -> "B = 5.5",
      "A = 5.0" -> "A = 5.0",
      "A = 005" -> "A = 005",
    )

  /** The digits without the point, behind the sign. How long the literal is matters, and on which side it stands. */
  @Test def aNumberBesideAnAlphanumericItemIsAText(): Unit =
    assertMeans(
      "X = 5" -> "X = '5'",
      "X = 1.25" -> "X = '125'",
      "X = -5" -> "X = '-5'",
      "X = +25" -> "X = '+25'",
      "X = -125" -> "X = '-12'",
      "X = -1250" -> "X = '-1250'",
      "-125 = X" -> "'-12' = X",
      "Y = -5" -> "Y = '5'",
      "-5 = Y" -> "'-' = Y",
      "Y = -50" -> "Y = '-50'",
      "X = 2 + 3" -> "X = '5'",
    )

  @Test def figurativeConstants(): Unit =
    assertMeans(
      "A = ZERO" -> "A = 0",
      "ZEROS < B" -> "0 < B",
      "X = ZEROES" -> "X = '000'",
      "X = SPACE" -> "X = ' '",
      "A = SPACES" -> "A = ' '",
      "SPACE = X" -> "' ' = X",
    )

  /** A whole number that is too long. The sign does not count, so A can be neither less nor greater than -1000. */
  @Test def literalsThatAreTooLongForTheItem(): Unit =
    assertMeans(
      "A = 1000" -> "FALSE",
      "A <> 1000" -> "TRUE",
      "A < 1000" -> "TRUE",
      "A <= 1000" -> "TRUE",
      "A > 1000" -> "FALSE",
      "A >= 1000" -> "FALSE",
      "1000 = A" -> "FALSE",
      "1000 > A" -> "TRUE",
      "1000 >= A" -> "TRUE",
      "1000 < A" -> "FALSE",
      "B > -1000" -> "FALSE",
      "-1000 < B" -> "FALSE",
      "A < 0999" -> "A < 0999",
      "A = 00005" -> "A = 00005",
      "A < 500 + 500" -> "TRUE",
    )

  @Test def literalsWithTooManyDecimalPlaces(): Unit =
    assertMeans(
      "A = 5.5" -> "FALSE",
      "5.5 NOT = A" -> "TRUE",
      "A < 5.5" -> "A < 5.5",
      "B = 5.50" -> "B = 5.50",
      "B = 5.05" -> "FALSE",
      "B = .2 * .2" -> "FALSE",
    )

  /** The length of a text of digits counts as that of a number. After that it is compared as a text. */
  @Test def aTextOfDigitsCanBeTooLongToo(): Unit =
    assertMeans(
      "A > '1000'" -> "FALSE",
      "A = '0005'" -> "A = '0005'",
      "A > '100A'" -> "A > '100A'",
      "X > '1000'" -> "X > '1000'",
    )

  /** The compiler does not see an item behind parentheses. It sees a number there, but not how long a text is. */
  @Test def parenthesesAroundAnOperand(): Unit =
    assertMeans(
      "(A) < 1000" -> "A < 1000",
      "1000 > (A)" -> "1000 > A",
      "((A)) = 5.5" -> "A = 5.5",
      "(A) < '1000'" -> "A < '1000'",
      "A < (1000)" -> "TRUE",
      "A = ((5.5))" -> "FALSE",
      "A < ('1000')" -> "A < '1000'",
      "('1000') > A" -> "'1000' > A",
      "A > 5 AND ('1000')" -> "A > 5 AND A > '1000'",
      "(A) < 5 OR 1000" -> "A < 5 OR A < 1000",
      "A < (5 OR 1000)" -> "A < 5 OR TRUE",
    )

  /** GnuCOBOL makes doubtful C code of this number, but only behind an item, and if it does not settle the result. */
  @Test def theSmallestNumberOf64Bits(): Unit =
    val smallest = "-9223372036854775808"
    for condition <- Seq(s"L > $smallest", s"L = ($smallest)", "L NOT < -009223372036854775808", s"(A) > $smallest",
        s"L = 5 OR $smallest") do
      assertNot(condition, s"item compared with $smallest")
    assertMeans(
      s"$smallest < L" -> s"$smallest < L",
      s"L + 0 > $smallest" -> s"(L + 0) > $smallest",
      s"A > $smallest" -> "FALSE",
      s"X = $smallest" -> s"X = '$smallest'",
      "L > -9223372036854775807" -> "L > -9223372036854775807",
      "L > -9223372036854775809" -> "L > -9223372036854775809",
      "L > 9223372036854775808" -> "L > 9223372036854775808",
    )

  @Test def expressions(): Unit =
    assertMeans(
      "A + 1 = C" -> "(A + 1) = C",
      "A = C * 2 - 1" -> "A = ((C * 2) - 1)",
      "(A + C) * 2 > B" -> "((A + C) * 2) > B",
      "A = - 5" -> "A = -(5)",
      "- A < 5" -> "-(A) < 5",
      "+ A < 5" -> "A < 5",
      "A + 1 = ZERO" -> "(A + 1) = 0",
      "A < 99999 + C" -> "A < (99999 + C)",
      "A = 2 * 3" -> "A = 6",
      "1 / 3 < A" -> "(1 / 3) < A",
    )

  @Test def classConditions(): Unit =
    assertMeans(
      "A NUMERIC" -> "A NUMERIC",
      "X IS ALPHABETIC" -> "X ALPHABETIC",
      "X IS ALPHABETIC-LOWER" -> "X ALPHABETIC-LOWER",
      "A IS NOT ALPHABETIC-UPPER" -> "NOT A ALPHABETIC-UPPER",
      "X NOT IS NUMERIC" -> "NOT X NUMERIC",
      "L IS NUMERIC" -> "L NUMERIC",
    )

  @Test def signConditions(): Unit =
    assertMeans(
      "A IS POSITIVE" -> "A > 0",
      "B NEGATIVE" -> "B < 0",
      "B IS ZERO" -> "B = 0",
      "B ZEROS" -> "B = 0",
      "A IS NOT POSITIVE" -> "NOT A > 0",
      "A NOT ZERO" -> "NOT A = 0",
      "X IS ZERO" -> "X = '000'",
      "A + B IS NEGATIVE" -> "(A + B) < 0",
      "(A - C) IS NOT ZERO" -> "NOT (A - C) = 0",
    )

  @Test def comparisonsOutsideTheSubset(): Unit =
    assertNot("5 = 5", "comparison of two literals")
    assertNot("'A' = 'A'", "comparison of two literals")
    assertNot("ZERO = 0", "comparison of two literals")
    assertNot("5 = 2 + 3", "comparison of two literals")
    assertNot("A + 1 = X", "alphanumeric item X compared with an expression")
    assertNot("A + 1 = '5'", "alphanumeric literal compared with an expression")
    assertNot("A + 1 = SPACE", "figurative constant SPACE compared with an expression")
    assertNot("X + 1 = A", "alphanumeric item X in an expression")
    assertNot("'1' + A = A", "alphanumeric literal in an expression")
    assertNot("A + ZERO = A", "figurative constant ZERO in an expression")
    assertNot("A = HIGH-VALUES", "figurative constant HIGH-VALUES in a condition")
    assertNot("X = ALL 'A'", "ALL literal in a condition")
    assertNot("FUNCTION LENGTH(X) = 3", "FUNCTION in a condition")
    assertNot("X (1:1) = 'A'", "parenthesis behind an operand (subscript or reference modification)")
    assertNot("A ** 2 = 4", "exponentiation (**)")
    assertNot("A OF X = 4", "undefined data name A OF X")
    assertNot("A = 5 UNEQUAL", "undefined data name UNEQUAL")

  @Test def classAndSignConditionsOutsideTheSubset(): Unit =
    assertNot("(A) IS NUMERIC", "class condition for an item in parentheses")
    assertNot("A + 1 IS NUMERIC", "class condition for an expression")
    assertNot("'5' IS NUMERIC", "class condition for a literal")
    assertNot("5 IS POSITIVE", "sign condition for a literal")
    assertNot("ZERO IS ZERO", "sign condition for a literal")
    assertNot("NUMERIC", "class or sign condition without an operand in front")
    assertNot("A = C IS NUMERIC", "class or sign condition without an operand in front")

  @Test def incompleteConditions(): Unit =
    assertNot("A", "value where a condition is expected")
    assertNot("A + 1", "value where a condition is expected")
    assertNot("= A", "condition that is not complete")
    assertNot("A =", "DISPLAY where an operand is expected", 13)
    assertNot("A = C +", "DISPLAY where an operand is expected", 13)
    assertNot("A C = 5", "C where an operator is expected")
    assertNot("A = 5 C", "C where an operator is expected")
    assertNot("A = 5 6", "numeric literal where an operator is expected")
    assertNot("A = C -5", "numeric literal where an operator is expected")
    assertNot("(A = 5", "DISPLAY where ) is expected", 13)
    assertNot("A = 5)", "parenthesis where an operand is expected")
    assertNot("A = ()", "parenthesis where an operand is expected")
    assertNot("A > C > 5", "condition where a value is expected")

  /** An IF on source line 12, with its condition on the lines behind it. */
  private def onLines(condition: Seq[String]): Array[Byte] =
    withData("01  A PIC 9(3).", "01  B PIC 9.", "01  C PIC 9.", "01  D PIC 9.", "01  E PIC 9.", "01  F PIC 9.")(
      ("IF" +: condition :+ "DISPLAY 'Y'.")*
    )

  @Test def parenthesesCanBeNested(): Unit =
    def nested(depth: Int) = onLines(Seq.fill(depth)("(") ++ Seq("A") ++ Seq.fill(depth)(")") :+ "= 5")
    assertEquals("A = 5", Meaning.ofFirstIf(nested(100)))
    assertRejected(nested(101), "parentheses nested more than 100 deep", 113)

  /** Each item on a right side needs one more intermediate result. One side of a comparison can have 30. */
  @Test def intermediateResults(): Unit =
    def sum(count: Int) = Seq.fill(count - 1)("A + (") ++ Seq("A") ++ Seq.fill(count - 1)(")")
    assertEquals(1, Frontend.compile(onLines(sum(30) :+ "= 5")).statements.size)
    val construct = "expression in a condition that needs more than 30 intermediate results at once"
    assertRejected(onLines(sum(31) :+ "= 5"), construct, 13)
    assertRejected(onLines("5 =" +: sum(31)), construct, 14)
