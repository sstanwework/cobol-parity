package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.NumericType;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Expected bytes were read back from GnuCOBOL's storage. The corpus programs compare whole calculations. */
class ArithmeticTest {

    private static Optional<BigDecimal> divide(String dividend, String divisor) {
        return Arithmetic.divide(new BigDecimal(dividend), new BigDecimal(divisor));
    }

    // Division

    @Test
    void aDivisionKeeps38Places() {
        assertEquals(Optional.of(new BigDecimal("0." + "3".repeat(38))), divide("1", "3"));
        assertEquals(Optional.of(new BigDecimal("-0." + "6".repeat(38))), divide("-2", "3"));
        assertEquals(Optional.of(new BigDecimal("0." + "3".repeat(38))), divide("0.1", "0.30"));
    }

    @Test
    void moreDecimalPlacesInTheDividendGiveMoreInTheResult() {
        assertEquals(Optional.of(new BigDecimal("0." + "3".repeat(39))), divide("1.0", "3"));
        assertEquals(Optional.of(new BigDecimal("0." + "3".repeat(40))), divide("1.000", "3.0"));
    }

    @Test
    void divisionByZeroHasNoResult() {
        assertEquals(Optional.empty(), divide("1", "0"));
        assertEquals(Optional.empty(), divide("0", "0.00"));
        assertEquals(Optional.of(BigDecimal.ZERO), divide("0.00", "3"));
    }

    @Test
    void theRemainderBelongsToTheQuotientAsItIsCut() {
        assertEquals(Optional.of(new BigDecimal("1")), remainder("7", "2", 0));
        assertEquals(Optional.of(new BigDecimal("0.0")), remainder("7", "2", 1));
        assertEquals(Optional.of(new BigDecimal("-1")), remainder("-7", "2", 0));
        assertEquals(Optional.of(new BigDecimal("1")), remainder("7", "-2", 0));
        assertEquals(Optional.empty(), remainder("7", "0", 0));
    }

    private static Optional<BigDecimal> remainder(String dividend, String divisor, int places) {
        return Arithmetic.remainder(
                new BigDecimal(dividend), new BigDecimal(divisor), divide(dividend, divisor), places);
    }

    // Storing

    private static Field one(String picture) {
        int digits = Fields.type(picture).length();
        return holding(picture, "0".repeat(digits - 1) + "1");
    }

    @ParameterizedTest
    @CsvSource({
        "-12.5, 99, false, 12",
        "12.5, 99, true, 13",
        "-12.5, S99, true, 1s",
        "12.49, 99, true, 12",
        "-12.49, S99, true, 1r",
        "0.4, S9, false, 0",
        "-0.4, S9, false, 0",
        "-0.4, S9, true, 0",
        "-0.5, S9, true, q",
        "99.5, 99, false, 99",
        "1.255, 9V99, true, 126",
        "1.255, 9V99, false, 125",
        "7, 9V99, false, 700",
        "0.005, V99, true, 01",
        "0.005, V99, false, 00",
        "-5, 99, false, 05",
        "0, S9, false, 0",
    })
    void aResultThatFitsIsStored(String result, String picture, boolean rounded, String expected) {
        for (boolean protect : new boolean[] {false, true}) {
            Field receiver = one(picture);
            assertFalse(Arithmetic.store(Optional.of(new BigDecimal(result)), receiver, rounded, protect));
            assertEquals(expected, stored(receiver));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "125, 99, false, 25",
        "-125, 99, false, 25",
        "-125, S99, false, 2u",
        "-100, S99, false, 0p",
        "99.5, 99, true, 00",
        "-99.5, S99, true, 0p",
        "12.5, V99, false, 50",
        "123456789, 999, false, 789",
    })
    void aResultThatIsTooLargeLosesItsHighDigitsOrIsNotStored(
            String result, String picture, boolean rounded, String expected) {
        Field receiver = one(picture);
        assertTrue(Arithmetic.store(Optional.of(new BigDecimal(result)), receiver, rounded, false));
        assertEquals(expected, stored(receiver));

        Field keeper = one(picture);
        assertTrue(Arithmetic.store(Optional.of(new BigDecimal(result)), keeper, rounded, true));
        assertEquals(stored(one(picture)), stored(keeper));
    }

    @Test
    void withoutAResultTheReceiverKeepsItsBytes() {
        for (boolean protect : new boolean[] {false, true}) {
            Field receiver = holding("S99", "xA");
            assertTrue(Arithmetic.store(Optional.empty(), receiver, true, protect));
            assertEquals("xA", stored(receiver));
        }
    }

    // The shortcut for small whole numbers

    @ParameterizedTest
    @CsvSource({
        "999, '1 2', 1, 559",
        "999, '1 2', 0, '1 2'",
        "S999, 00p, 0, 00p",
        "S999, 12A, 0, 12A",
        "S999, 12A, 1, 121",
        "999, 999, 1, 000",
        "S9V9, 0u, 1, 05",
    })
    void addingAWholeNumber(String picture, String bytes, int number, String expected) {
        Field receiver = holding(picture, bytes);
        Arithmetic.addWhole(receiver, number);
        assertEquals(expected, stored(receiver));
    }

    @Test
    void subtractingTheLowestWholeNumberAddsIt() {
        Field receiver = holding("S" + "9".repeat(12), "0".repeat(12));
        Arithmetic.subtractWhole(receiver, Integer.MIN_VALUE);
        assertEquals("00214748364x", stored(receiver));
        Arithmetic.subtractWhole(receiver, -Integer.MAX_VALUE);
        assertEquals("00000000000q", stored(receiver));
    }

    @Test
    void whatTakesTheShortcut() {
        assertTrue(Arithmetic.hasShortcut(new NumericType(9, 0, true)));
        assertFalse(Arithmetic.hasShortcut(new NumericType(10, 0, false)));
        assertFalse(Arithmetic.hasShortcut(new NumericType(3, 1, false)));
        assertTrue(Arithmetic.hasShortcut(new BigDecimal("2147483647")));
        assertTrue(Arithmetic.hasShortcut(new BigDecimal("-2147483648")));
        assertFalse(Arithmetic.hasShortcut(new BigDecimal("2147483648")));
        assertFalse(Arithmetic.hasShortcut(new BigDecimal("0.0")));
    }

    /** Binary floating point cannot hold most decimal fractions, so it must not come near a number. */
    @Test
    void noBinaryFloatingPoint() throws IOException {
        Pattern floating = Pattern.compile(
                "\\b(float|double|Float|Double|floatValue|doubleValue|Math\\.(pow|round))\\b");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")).toList();
            assertTrue(sources.size() > 5, "the sources were found");
            for (Path source : sources) {
                assertFalse(floating.matcher(Files.readString(source)).find(), source::toString);
            }
        }
    }
}
