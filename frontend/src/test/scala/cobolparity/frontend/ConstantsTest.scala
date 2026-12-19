package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.ir.Operator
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
    assertFolds("1.50", SUBTRACT, "1.5", ".00")
    assertFolds("0", ADD, "0", "0")

  @Test def divisionsThatComeOutEven(): Unit =
    assertFolds("6", DIVIDE, "2", "3")
    assertFolds("7.5", DIVIDE, "2.5", "3")
    assertFolds("7.5", DIVIDE, "3", "2.5")
    assertFolds("0", DIVIDE, "5", "0")
    assertFolds("-6", DIVIDE, "0.5", "-12")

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
        (most + "9", DIVIDE, "0"),
      )
    do
      val e = assertThrows(
        classOf[UnsupportedFeatureException],
        () => { Constants.fold(operator, number(left), number(right), 7); () },
      )
      assertEquals(UnsupportedFeature("operation on two literals that takes more than 18 digits", 7), e.diagnostic)
