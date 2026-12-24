package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.GroupType;
import cobolparity.ir.Index;
import cobolparity.ir.InitialValue;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.ReferenceModification;
import cobolparity.ir.Sender;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import cobolparity.runtime.Numbers;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * The data items of one run. A record is an item at level 01 or 77 together with the items that redefine it. Each
 * record has a byte array of its own, as large as the largest of its items. A reference is found anew each time it is
 * used, with GnuCOBOL's arithmetic, and the run stops if it leaves its record. docs/adr/0008-records-and-tables.md
 * gives the reasons.
 *
 * <p>Outside the engine a copy serves to try what a run would do with other bytes, and finds references as the run does.
 */
public final class WorkingStorage {
    /** The records in source order. */
    private final List<Record> records;

    /** Where each item lies that a reference can name, by the name that references give it. Copies share it. */
    private final Map<String, Place> places;

    /** The line of the statement whose references are being found. A stop names it. */
    private int line;

    /**
     * @param item the original item at level 01 or 77
     * @param items how many items at that level share the record
     */
    private record Record(DataItem item, int items, byte[] bytes) {}

    /**
     * An item that a reference can name. Its first occurrence starts at its offset, with every subscript 1.
     *
     * @param record the number of its record, counted from 0
     * @param tables the size of one occurrence of each table the item lies in, from the outermost one. The item is the
     *     last of them if it has OCCURS itself
     */
    private record Place(DataItem item, int record, List<Integer> tables) {}

    /** Where a reference points now. Its type has length 0 only for a reference modification. */
    private record Location(byte[] record, int offset, DataType type) {
        Field field() {
            return new Field(record, offset, type);
        }
    }

    /**
     * Lays out the records and gives each item the value it has when the program starts. A record holds binary zeros
     * first. Its original item then gets its start value, and the items that redefine it get none, as in GnuCOBOL.
     */
    public WorkingStorage(List<DataItem> items) {
        records = new ArrayList<>();
        Map<String, Place> named = new HashMap<>();
        for (List<DataItem> record : records(items)) {
            byte[] bytes = new byte[record.stream().mapToInt(WorkingStorage::size).max().orElseThrow()];
            records.add(new Record(record.getFirst(), record.size(), bytes));
            for (DataItem item : record) {
                addPlaces(named, item, "", records.size() - 1, List.of());
            }
            start(record.getFirst(), bytes, 0);
        }
        places = Map.copyOf(named);
    }

    /** Gives each record bytes that it had before. @param bytes as {@link #bytes()} returns them */
    public WorkingStorage(List<DataItem> items, byte[] bytes) {
        this(items);
        fill(bytes);
    }

    private WorkingStorage(WorkingStorage layout, byte[] bytes) {
        records = new ArrayList<>();
        for (Record record : layout.records) {
            records.add(new Record(record.item(), record.items(), new byte[record.bytes().length]));
        }
        places = layout.places;
        fill(bytes);
    }

    private void fill(byte[] bytes) {
        int size = records.stream().mapToInt(record -> record.bytes().length).sum();
        if (bytes.length != size) {
            throw new IllegalArgumentException(bytes.length + " bytes for " + size);
        }
        int offset = 0;
        for (Record record : records) {
            System.arraycopy(bytes, offset, record.bytes(), 0, record.bytes().length);
            offset += record.bytes().length;
        }
    }

    /** Storage of its own with the same items, holding {@code bytes}. @param bytes as {@link #bytes()} returns them */
    public WorkingStorage holding(byte[] bytes) {
        return new WorkingStorage(this, bytes);
    }

    /** Storage of its own with the same items and bytes. */
    public WorkingStorage copy() {
        return holding(bytes());
    }

    /** The items at level 01 and 77, each with the ones that redefine it. */
    private static List<List<DataItem>> records(List<DataItem> items) {
        List<List<DataItem>> records = new ArrayList<>();
        for (DataItem item : items) {
            if (!item.redefines()) {
                records.add(new ArrayList<>());
            }
            records.getLast().add(item);
        }
        return records;
    }

    /** How many bytes an item at level 01 or 77 takes in its record, with all its occurrences. */
    private static int size(DataItem item) {
        return Math.multiplyExact(item.type().length(), item.occurs().orElse(1));
    }

    /** @param qualifiers what follows the name of the item in a reference, such as {@code " OF G OF R"} */
    private static void addPlaces(
            Map<String, Place> places, DataItem item, String qualifiers, int record, List<Integer> tables) {
        List<Integer> inside = tables;
        if (item.occurs().isPresent()) {
            List<Integer> more = new ArrayList<>(tables);
            more.add(item.type().length());
            inside = List.copyOf(more);
        }
        String below = qualifiers;
        if (!item.name().equals(DataItem.FILLER)) {
            String name = item.name() + qualifiers;
            places.put(name, new Place(item, record, inside));
            below = " OF " + name;
        }
        for (DataItem inner : item.items()) {
            addPlaces(places, inner, below, record, inside);
        }
    }

    /** A copy of every record's bytes, one record after the other in source order. */
    public byte[] bytes() {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        records.forEach(record -> all.writeBytes(record.bytes()));
        return all.toByteArray();
    }

    /**
     * Calls {@code action} for each record, in source order, with its original item and a field over all its bytes. The
     * field has the type of that item if it is alone in the record, otherwise it is a group.
     */
    void forEachRecord(BiConsumer<DataItem, Field> action) {
        for (Record record : records) {
            DataType type = record.items() == 1 ? record.item().type() : new GroupType(record.bytes().length);
            action.accept(record.item(), new Field(record.bytes(), 0, type));
        }
    }

    /** From now on, references are found for the statement on this line. */
    void at(int line) {
        this.line = line;
    }

    /** The type of an item, whatever its subscripts. */
    public DataType typeOf(DataReference reference) {
        return place(reference).item().type();
    }

    /**
     * The bytes a reference stands for now.
     *
     * @throws RunStoppedException if one of them lies outside its record, or if the length is negative
     */
    public Field field(DataReference reference) {
        return locate(reference).field();
    }

    /**
     * The field of a sender, found now. Reading its bytes later reads what it holds then. A figurative constant has
     * none.
     */
    public Optional<Field> find(Sender sender) {
        return switch (sender) {
            case DataReference item -> Optional.of(field(item));
            case AlphanumericLiteral literal -> Optional.of(Field.of(literal));
            case NumericLiteral literal -> Optional.of(Field.of(literal));
            case FigurativeConstant constant -> Optional.empty();
        };
    }

    /**
     * Whether a MOVE copies its sender before its first receiver, and gives each receiver that copy. GnuCOBOL does that
     * when there are several receivers and the sender has subscripts or a reference modification.
     */
    public static boolean copiesSender(Sender sender, int receivers) {
        return receivers > 1
                && sender instanceof DataReference item
                && (!item.subscripts().isEmpty() || item.part().isPresent());
    }

    /**
     * {@code MOVE sender TO receiver}, with the field that the sender was found at.
     *
     * @param from as {@link #find} gave it for the sender
     * @param copy the copy of the sender that the MOVE took before its first receiver, if {@link #copiesSender} says
     *     that it takes one
     * @throws RunStoppedException if the sender and the receiver share bytes and one of them is a number, also when the
     *     receiver gets a copy, or if a literal is moved into a reference modification longer than its item
     */
    public void move(Sender sender, Optional<Field> from, Optional<Field> copy, DataReference receiver) {
        Field to = field(receiver);
        switch (sender) {
            case DataReference item -> {
                if (Move.overlapsWithANumber(from.orElseThrow(), to)) {
                    throw RunStoppedException.overlappingMove(describe(item), describe(receiver), line);
                }
                if (copy.isPresent()) {
                    Move.moveCopy(copy.get(), to);
                } else {
                    Move.move(from.orElseThrow(), to);
                }
            }
            case AlphanumericLiteral literal -> moveLiteral(from.orElseThrow(), to, receiver);
            case NumericLiteral literal -> moveLiteral(from.orElseThrow(), to, receiver);
            case FigurativeConstant constant -> fill(to, constant);
        }
    }

    /**
     * GnuCOBOL makes a literal as long as the receiver's item, and moves as many bytes from it as a reference
     * modification takes. Those beyond the item come from memory it does not own. Into an item of one byte, its compiler
     * stores a literal that is not blank without looking at the length, so a part of length 0 gets a byte there too.
     */
    private void moveLiteral(Field literal, Field to, DataReference receiver) {
        int size = place(receiver).item().type().length();
        Field into = to.type().length() == 0 && size == 1 && Move.isStoredWithoutLength(literal)
                ? locate(receiver, true).field()
                : to;
        if (into.type().length() > size) {
            throw RunStoppedException.literalPastItsItem(describe(receiver), into.type().length(), size, line);
        }
        Move.moveLiteral(literal, into);
    }

    /**
     * {@code INITIALIZE reference}: text becomes spaces and numbers zeros, in every item below and every occurrence.
     * Elementary FILLER items keep their bytes, and so does every redefinition below the item, but in a table the
     * occurrences after the first become copies of the first. A reference modification becomes spaces.
     */
    void initialize(DataReference reference) {
        Location location = locate(reference);
        if (reference.part().isPresent()) {
            Move.moveSpaces(location.field());
        } else {
            clear(place(reference).item(), location.record(), location.offset());
        }
    }

    private Place place(DataReference reference) {
        Place place = places.get(reference.name());
        if (place == null) {
            throw new IllegalArgumentException("no data item " + reference.name());
        }
        if (reference.subscripts().size() != place.tables().size()) {
            throw new IllegalArgumentException(reference.subscripts().size() + " subscripts for " + reference.name());
        }
        return place;
    }

    /**
     * Works out a place as GnuCOBOL does: the first byte of the item, plus each subscript less one times the size of an
     * occurrence, plus the start of the reference modification less one. GnuCOBOL does each of these products with
     * 32-bit integers, so one that does not fit there stops the run too.
     */
    private Location locate(DataReference reference) {
        return locate(reference, false);
    }

    /** @param oneByte whether a reference modification takes one byte from its start, whatever its length says */
    private Location locate(DataReference reference, boolean oneByte) {
        Place place = place(reference);
        byte[] record = records.get(place.record()).bytes();
        DataItem item = place.item();
        long offset = item.offset();
        boolean fits = true;
        for (int i = reference.subscripts().size() - 1; i >= 0; i--) {
            long term = ((long) subscript(reference.subscripts().get(i)) - 1) * place.tables().get(i);
            fits &= isInt(term);
            offset += term;
        }
        long length = item.type().length();
        if (reference.part().isPresent()) {
            ReferenceModification part = reference.part().get();
            long before = (long) subscript(part.start()) - 1;
            fits &= isInt(before);
            offset += before;
            length = oneByte ? 1 : part.length().isPresent() ? length(part.length().get()) : length - before;
            if (length < 0) {
                throw RunStoppedException.negativeLength(describe(reference), length, line);
            }
            if (length == 0) {
                // No byte is touched, wherever it starts.
                return new Location(record, 0, new AlphanumericType(0));
            }
            fits &= isInt(length);
        }
        if (!fits) {
            throw RunStoppedException.tooFarForThirtyTwoBits(describe(reference), line);
        }
        int size = record.length;
        if (offset < 0 || offset + length > size) {
            throw RunStoppedException.outsideItsRecord(describe(reference), offset + 1, offset + length, size, line);
        }
        DataType type = reference.part().isPresent() ? new AlphanumericType((int) length) : item.type();
        return new Location(record, (int) offset, type);
    }

    private static boolean isInt(long number) {
        return number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
    }

    /**
     * A subscript or a start. A plain item is read in another way than an item with a literal, and a table element in
     * yet another way.
     */
    private int subscript(Index index) {
        return switch (index) {
            case Index.Literal literal -> literal.value();
            case Index.Item item -> item.item().subscripts().isEmpty()
                    ? Numbers.readSubscript(field(item.item()))
                    : Numbers.readElementSubscript(field(item.item()));
            case Index.Sum sum -> Numbers.readChoice(field(sum.item())) + sum.addend();
        };
    }

    /** The length of a reference modification. A plain item is read like the item of a sum. */
    private int length(Index index) {
        return switch (index) {
            case Index.Literal literal -> literal.value();
            case Index.Item item -> Numbers.readChoice(field(item.item()));
            case Index.Sum sum -> Numbers.readChoice(field(sum.item())) + sum.addend();
        };
    }

    /** A reference about as it is written, such as {@code T OF R(I + 1)(2:L)}. */
    static String describe(DataReference reference) {
        StringBuilder text = new StringBuilder(reference.name());
        if (!reference.subscripts().isEmpty()) {
            text.append(reference.subscripts().stream()
                    .map(WorkingStorage::describe)
                    .collect(Collectors.joining(" ", "(", ")")));
        }
        reference.part().ifPresent(part -> text.append('(')
                .append(describe(part.start()))
                .append(':')
                .append(part.length().map(WorkingStorage::describe).orElse(""))
                .append(')'));
        return text.toString();
    }

    private static String describe(Index index) {
        return switch (index) {
            case Index.Literal literal -> Integer.toString(literal.value());
            case Index.Item item -> describe(item.item());
            case Index.Sum sum -> describe(sum.item())
                    + (sum.addend() < 0 ? " - " + -(long) sum.addend() : " + " + sum.addend());
        };
    }

    // Start values and INITIALIZE

    /** Gives one occurrence of an item, at {@code offset}, its start value, with everything below it. */
    private static void start(DataItem item, byte[] record, int offset) {
        Field field = new Field(record, offset, item.type());
        if (item.value().isPresent()) {
            start(field, item.value().get());
        } else if (item.items().isEmpty()) {
            startWithoutValue(field);
        } else {
            forEachBelow(item, offset, (below, at) -> start(below, record, at));
        }
    }

    /**
     * Gives one occurrence of an item, at {@code offset}, the value that INITIALIZE gives, with everything below it. Of
     * a table below it, GnuCOBOL sets the first occurrence and copies that over the others, with the bytes of FILLER
     * items in it. A table in which nothing is set keeps its bytes.
     */
    private static void clear(DataItem item, byte[] record, int offset) {
        if (item.items().isEmpty()) {
            startWithoutValue(new Field(record, offset, item.type()));
            return;
        }
        int shift = offset - item.offset();
        for (DataItem below : item.items()) {
            if (below.redefines() || !isSetByInitialize(below)) {
                continue;
            }
            int at = below.offset() + shift;
            clear(below, record, at);
            int size = below.type().length();
            for (int i = 1; i < below.occurs().orElse(1); i++) {
                System.arraycopy(record, at, record, at + i * size, size);
            }
        }
    }

    /** Whether INITIALIZE sets anything in an item: an elementary item that has a name, or a group with one below it. */
    private static boolean isSetByInitialize(DataItem item) {
        if (item.items().isEmpty()) {
            return !item.name().equals(DataItem.FILLER);
        }
        return item.items().stream().anyMatch(below -> !below.redefines() && isSetByInitialize(below));
    }

    /**
     * Calls {@code action} with each item below one occurrence of a group, once for each of its occurrences, and with
     * the offset where that occurrence starts. Items that redefine others are left out, with everything below them.
     *
     * @param offset where the occurrence of the group starts
     */
    private static void forEachBelow(DataItem group, int offset, BiConsumer<DataItem, Integer> action) {
        int shift = offset - group.offset();
        for (DataItem below : group.items()) {
            if (below.redefines()) {
                continue;
            }
            for (int i = 0; i < below.occurs().orElse(1); i++) {
                action.accept(below, below.offset() + shift + i * below.type().length());
            }
        }
    }

    private static void start(Field field, InitialValue value) {
        switch (value) {
            case AlphanumericLiteral literal -> Move.placeText(Field.of(literal), field);
            case NumericLiteral literal -> Move.moveLiteral(Field.of(literal), field);
            case FigurativeConstant constant -> fill(field, constant);
        }
    }

    private static void fill(Field field, FigurativeConstant constant) {
        switch (constant) {
            case SPACE -> Move.moveSpaces(field);
            case ZERO -> Move.moveZeros(field);
        }
    }

    /** The start value of an elementary item without VALUE, which INITIALIZE gives too. */
    private static void startWithoutValue(Field field) {
        switch (field.type()) {
            case AlphanumericType type -> Move.moveSpaces(field);
            case NumericType type -> Move.moveZeros(field);
            case GroupType type -> throw new IllegalArgumentException("a group has items: " + type);
        }
    }
}
