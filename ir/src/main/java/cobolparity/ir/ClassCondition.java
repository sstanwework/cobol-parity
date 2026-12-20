package cobolparity.ir;

import java.util.Objects;

/** {@code item IS NUMERIC} and the other class conditions. */
public record ClassCondition(DataReference item, CharacterClass characters) implements Condition {
    public ClassCondition {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(characters, "characters");
    }
}
