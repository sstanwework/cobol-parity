package cobolparity.oracle.coverage;

import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Index;
import cobolparity.ir.NumericType;
import cobolparity.ir.ReferenceModification;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds where references point, as the engine finds them, and pins them there. A pinned reference has literals in place
 * of its subscripts, start and length, so it points at the same bytes in every state: a statement can then be carried
 * out on a state of its own, and what it stored is found again after the stores that changed its subscripts.
 */
final class Places {
    /** How the numbers in subscripts, starts and lengths are read. */
    enum Reading {
        /** As the engine reads them. */
        AS_THE_ENGINE,
        /** A byte that is no digit counts as 0, and a number does not lose what does not fit in 32 bits. */
        BAD_BYTES_AS_ZERO,
        /** A table element on its own is read as any other item is. */
        ELEMENT_AS_ITEM
    }

    /** A place that 32 bits cannot reach, which the engine would stop at. */
    static final class TooFar extends RuntimeException {
        private static final long serialVersionUID = 1;

        TooFar(long number) {
            super(number + " does not fit in 32 bits");
        }
    }

    /**
     * A reference pinned where it points.
     *
     * @param outsideItsTable whether one of its subscripts, or of those inside them, lies outside 1 to the OCCURS count
     * @param noLength whether it, or a reference inside its subscripts, has a part of length 0
     */
    record Pinned(DataReference reference, boolean outsideItsTable, boolean noLength) {}

    private final Map<String, DataItem> items = new HashMap<>();
    /** For each item, the OCCURS counts of the tables it lies in, the outermost first, as its subscripts stand. */
    private final Map<String, List<Integer>> counts = new HashMap<>();

    /** @param records the items at level 01 and 77, with everything below them */
    Places(List<DataItem> records) {
        records.forEach(record -> add(record, "", List.of()));
    }

    /** As the engine names items: FILLER is left out, and each name is followed by those of the groups around it. */
    private void add(DataItem item, String qualifiers, List<Integer> tables) {
        List<Integer> inside = tables;
        if (item.occurs().isPresent()) {
            List<Integer> more = new ArrayList<>(tables);
            more.add(item.occurs().getAsInt());
            inside = List.copyOf(more);
        }
        String below = qualifiers;
        if (!item.name().equals(DataItem.FILLER)) {
            String name = item.name() + qualifiers;
            items.put(name, item);
            counts.put(name, inside);
            below = " OF " + name;
        }
        for (DataItem inner : item.items()) {
            add(inner, below, inside);
        }
    }

    DataItem itemOf(DataReference reference) {
        DataItem item = items.get(reference.name());
        if (item == null) {
            throw new IllegalArgumentException("no data item " + reference.name());
        }
        return item;
    }

    /**
     * The first other item with the same name that takes as many subscripts, as a name: the item that a qualified
     * reference would name if it were qualified otherwise. Items are taken in the order of their names.
     */
    Optional<String> namesake(DataReference reference) {
        String own = reference.name();
        String word = firstWord(own);
        int tables = counts.get(own).size();
        return items.keySet().stream()
                .filter(name -> !name.equals(own) && firstWord(name).equals(word) && counts.get(name).size() == tables)
                .sorted()
                .findFirst();
    }

    private static String firstWord(String name) {
        int space = name.indexOf(' ');
        return space < 0 ? name : name.substring(0, space);
    }

    /**
     * Pins a reference where it points in {@code state}, reading its subscripts, its start and its length in the order
     * the engine reads them. Reading changes {@code state} as it changes the engine's storage.
     *
     * @throws TooFar if {@code reading} gives a number that does not fit in 32 bits
     * @throws cobolparity.engine.RunStoppedException if a reference inside the subscripts points outside its record
     */
    Pinned pinned(State state, DataReference reference, Reading reading) {
        Pinning pinning = new Pinning(state, reading);
        DataReference pinned = pinning.pin(reference);
        return new Pinned(pinned, pinning.outside, pinning.noLength);
    }

    private final class Pinning {
        private final State state;
        private final Reading reading;
        private boolean outside;
        private boolean noLength;

        Pinning(State state, Reading reading) {
            this.state = state;
            this.reading = reading;
        }

        /** The engine reads the subscripts from the last to the first, then the start, then the length. */
        DataReference pin(DataReference reference) {
            List<Integer> tables = counts.get(reference.name());
            Index[] subscripts = new Index[reference.subscripts().size()];
            for (int i = subscripts.length - 1; i >= 0; i--) {
                long number = subscript(reference.subscripts().get(i));
                outside |= number < 1 || number > tables.get(i);
                subscripts[i] = literal(number);
            }
            Optional<ReferenceModification> part = Optional.empty();
            if (reference.part().isPresent()) {
                ReferenceModification written = reference.part().get();
                long start = subscript(written.start());
                Optional<Index> length = Optional.empty();
                long size = itemOf(reference).type().length() - (start - 1);
                if (written.length().isPresent()) {
                    size = length(written.length().get());
                    length = Optional.of(literal(size));
                }
                noLength |= size == 0;
                part = Optional.of(new ReferenceModification(literal(start), length));
            }
            return new DataReference(reference.name(), Arrays.asList(subscripts), part);
        }

        private Index literal(long number) {
            if (number != (int) number) {
                throw new TooFar(number);
            }
            return new Index.Literal((int) number);
        }

        private long subscript(Index index) {
            return switch (index) {
                case Index.Literal literal -> literal.value();
                case Index.Item item -> item.item().subscripts().isEmpty()
                        ? plainItem(item.item())
                        : element(item.item());
                case Index.Sum sum -> withLiteral(sum.item(), sum.addend());
            };
        }

        private long length(Index index) {
            return switch (index) {
                case Index.Literal literal -> literal.value();
                case Index.Item item -> withLiteral(item.item(), 0);
                case Index.Sum sum -> withLiteral(sum.item(), sum.addend());
            };
        }

        private long plainItem(DataReference item) {
            Field field = state.field(pin(item));
            Field before = State.copy(field);
            int number = Numbers.readSubscript(field);
            return reading == Reading.BAD_BYTES_AS_ZERO ? badBytesAsZero(before) : number;
        }

        private long element(DataReference item) {
            Field field = state.field(pin(item));
            return reading == Reading.ELEMENT_AS_ITEM
                    ? Numbers.readSubscript(field)
                    : Numbers.readElementSubscript(field);
        }

        private long withLiteral(DataReference item, int addend) {
            Field field = state.field(pin(item));
            Field before = State.copy(field);
            // In 32 bits, as the engine adds.
            int number = Numbers.readChoice(field) + addend;
            return reading == Reading.BAD_BYTES_AS_ZERO ? badBytesAsZero(before) + addend : number;
        }
    }

    /** The whole number in an item where a byte that is no digit counts as 0, as far as a long reaches. */
    private static long badBytesAsZero(Field field) {
        NumericType type = (NumericType) field.type();
        if (type.digits() - type.scale() <= 18) {
            return Bytes.whole(field, false);
        }
        byte[] bytes = field.bytes();
        boolean negative = type.signed() && Bytes.isNegativeDigit(Bytes.last(bytes));
        byte[] digits = negative ? Bytes.withoutSign(bytes) : bytes;
        BigInteger number = BigInteger.ZERO;
        for (int i = 0; i < type.digits() - type.scale(); i++) {
            int digit = Bytes.isDigit(digits[i]) ? digits[i] - '0' : 0;
            number = number.multiply(BigInteger.TEN).add(BigInteger.valueOf(digit));
        }
        BigInteger signed = negative ? number.negate() : number;
        return signed.bitLength() < 64 ? signed.longValue() : negative ? Long.MIN_VALUE : Long.MAX_VALUE;
    }
}
