package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.ir.{NumericLiteral, Operator}
import cobolparity.ir.Operator.{ADD, DIVIDE, MULTIPLY, SUBTRACT}
import org.junit.jupiter.api.Assertions.{assertEquals, assertThrows}
import org.junit.jupiter.api.Test

/** Operations on two literals. The scales are those GnuCOBOL's compiler writes into its C code. */
class ConstantsTest:

  private def assertFolds(left: String, operator: Operator, right: String, result: String): Unit =
    assertEquals(Some(number(result)), Constants.fold(operator, number(left), number(right), 1))

  private def assertNotFolded(left: String, operator: Operator, right: String): Unit =
    assertEquals(None, Constants.fold(operator, number(left), number(right), 1))

  @Test def sumsDifferencesAndProducts(): Unit =
    assertFolds("1", ADD, "2", "3")
    assertFolds("1.25", ADD, "-2.5", "-1.25")
    assertFolds("0.01", SUBTRACT, "1", "-.99")
    assertFolds("1.5", MULTIPLY, "-0.5", "-.75")
    assertFolds("+5", ADD, "0", "5")

  @Test def zerosAtTheEndOfTheDecimalPlacesGo(): Unit =
    assertFolds("0.5", ADD, "0.5", "1")
    assertFolds("1.50", MULTIPLY, "2", "3")
    assertFolds("10", MULTIPLY, "10", "100")
    assertFolds("1.10", ADD, "1.10", "2.2")

  @Test def aZeroKeepsItsPlaces(): Unit =
    assertEquals(
      Some(NumericLiteral(NumericLiteral.Sign.NONE, "0", 2)),
      Constants.fold(SUBTRACT, number("1.50"), number("1.5"), 1),
    )
    assertFolds("0", ADD, "0", "0")

  /** 0.2 * 0.2 gives the single digit 4 with two decimal places. The literal .04 has two digits. */
  @Test def aResultWithFewerDigitsThanPlacesIsNotUsedAgain(): Unit =
    val short = NumericLiteral(NumericLiteral.Sign.NONE, "4", 2)
    assertEquals(Some(short), Constants.fold(MULTIPLY, number("0.2"), number("0.2"), 1))
    for operator <- Operator.values do
      assertEquals(None, Constants.fold(operator, short, number("5"), 1))
      assertEquals(None, Constants.fold(operator, number("5"), short, 1))
      assertEquals(None, Constants.fold(operator, short, number("1" + "0" * 30), 1))
    assertFolds(".04", MULTIPLY, "5", ".2")

  @Test def divisionsThatComeOutEven(): Unit =
    assertFolds("6", DIVIDE, "2", "3")
    assertFolds("7.5", DIVIDE, "2.5", "3")
    assertFolds("7.5", DIVIDE, "3", "2.5")
    assertFolds("0", DIVIDE, "5", "0")
    assertFolds("-6", DIVIDE, "0.5", "-12")

  /** The dividend gets the decimal places of the divisor on top of its own. */
  @Test def divisionsWithDecimalPlacesOnBothSides(): Unit =
    assertFolds("20.7", DIVIDE, "1.5", "13.8")
    assertFolds(".7", DIVIDE, "-.5", "-1.4")
    assertFolds("1.00", DIVIDE, "0.8", "1.25")
    assertFolds("3.00", DIVIDE, "4", ".75")
    assertNotFolded("1.0", DIVIDE, "0.8")
    assertNotFolded("1", DIVIDE, "0.8")
    assertNotFolded("207", DIVIDE, "15")

  @Test def otherDivisionsAreLeftToTheRun(): Unit =
    assertNotFolded("1", DIVIDE, "3")
    assertNotFolded("1", DIVIDE, "2")
    assertNotFolded("5", DIVIDE, "0")
    assertNotFolded("0", DIVIDE, "0")
    assertNotFolded("0.0", DIVIDE, "5")
    assertNotFolded("0", DIVIDE, "0.5")

  @Test def moreThan18Digits(): Unit =
    val most = "9" * 18
    assertFolds(most, ADD, "0", most)
    assertFolds("0" * 10 + most, ADD, "0", most)
    for (left, operator, right) <- Seq(
        (most, ADD, "1"),
        ("1" + "0" * 18, SUBTRACT, "1"),
        ("1", ADD, "1" + "0" * 18),
        (most, ADD, "0.1"),
        ("1234567890", MULTIPLY, "1234567890"),
        (most, DIVIDE, "0.1"),
        ("99999999999999999.9", DIVIDE, "0.1"),
        (most + "9", DIVIDE, "0"),
      )
    do
      val e = assertThrows(
        classOf[UnsupportedFeatureException],
        () => { Constants.fold(operator, number(left), number(right), 7); () },
      )
      assertEquals(UnsupportedFeature("operation on two literals that takes more than 18 digits", 7), e.diagnostic)
