package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;

import cobolparity.ir.CharacterClass;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every expected result was observed: GnuCOBOL 3.1.2 tested an item with these bytes for each class. */
class CharacterClassesTest {

    private static String classesOf(Field field) {
        return Arrays.stream(CharacterClass.values())
                .filter(characters -> CharacterClasses.contains(characters, field))
                .map(CharacterClass::name)
                .collect(Collectors.joining(" "));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "none", value = {
        "999, 123, NUMERIC",
        "999, ' 12', none",
        "999, '12 ', none",
        "999, 12q, none",
        "S999, 123, NUMERIC",
        "S999, 12q, NUMERIC",
        "S999, 12z, none",
        "S999, 1q2, none",
        "S99V9, 00p, NUMERIC",
        "XXX, 123, NUMERIC",
        "XXX, 12q, none",
        "XXX, '12 ', none",
        "XXX, ABC, ALPHABETIC ALPHABETIC_UPPER",
        "XXX, abc, ALPHABETIC ALPHABETIC_LOWER",
        "XXX, 'aB ', ALPHABETIC",
        "XXX, 'A  ', ALPHABETIC ALPHABETIC_UPPER",
        "XXX, '   ', ALPHABETIC ALPHABETIC_LOWER ALPHABETIC_UPPER",
        "XXX, A1B, none",
        "XXX, A-B, none",
        "X, [, none",
        "X, @, none",
        "X, '`', none",
        "X, {, none",
        "X, /, none",
        "X, :, none",
        "999, '   ', ALPHABETIC ALPHABETIC_LOWER ALPHABETIC_UPPER",
        "S999, ' ab', ALPHABETIC ALPHABETIC_LOWER",
        "S9, q, NUMERIC ALPHABETIC ALPHABETIC_LOWER",
    })
    void everyCharacterMustBeInTheClass(String picture, String bytes, String classes) {
        Field field = holding(picture, bytes);

        assertEquals(classes == null ? "" : classes, classesOf(field));
        assertEquals(bytes, stored(field), "bytes afterwards");
    }
}
