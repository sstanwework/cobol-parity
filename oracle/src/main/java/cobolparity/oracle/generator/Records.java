package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Draws records and the references that statements use to reach their items. A record is a group with items at levels
 * 02 to 49, FILLER, tables, VALUE and REDEFINES, or an elementary item at level 01, with the redefinitions at level 01
 * that follow it. Items in different groups share names now and then, so that references need qualifiers.
 *
 * <p>Every reference has one place, worked out here as GnuCOBOL works it out, and the place lies inside its record.
 * Subscripts, starts and lengths are literals or come from index items that no statement changes. What GnuCOBOL reads
 * from such an item is written out here: as a subscript or a start each byte counts as its distance from {@code 0};
 * behind {@code +} or {@code -} and as a length a byte that is no digit counts as 0. Of a number of ten digits only the
 * lower 32 bits count. See docs/adr/0008-records-and-tables.md.
 */
final class Records {
    /** How deep groups are nested, the record included. */
    private static final int MAX_DEPTH = 4;
    /** How many tables a table can stand in. */
    private static final int MAX_TABLES = 2;
    private static final int MAX_INDEXES = 6;
    private static final int MAX_DIGITS = 18;
    /** A subscript or a part stands behind a name on the same line, so the name has to leave room for it. */
    static final int LONGEST_NAME = 30;
    /** Bytes in an index item that are no digits, and what GnuCOBOL reads from them as a subscript: '0' less 1 to 8. */
    private static final String BELOW_ZERO = "/.-,+*)(";
    /** Bytes that GnuCOBOL turns into the digit 0 when it reads them at the end of an element that stands alone. */
    private static final List<Character> REPAIRED = List.of(':', ';', '?', '/', ')', '(', '*', 'A');

    /** What the records need from the program around them. */
    interface Program {
        /** A name that no other item, condition name or paragraph has. */
        String newName();

        /** Such a name of at most eight characters, for an index item. */
        String indexName();

        /** A VALUE that GnuCOBOL compiles for an elementary item with this picture. */
        Term value(Picture picture);

        /** Condition names for an elementary item, often none. */
        List<SourceConditionName> conditionNames(SourceItem item);

        SourceItem.Wording wording();

        List<Look> looks(int count);
    }

    /** What a reference stands for. */
    enum Kind {
        ELEMENTARY,
        GROUP,
        PART
    }

    /**
     * A reference that statements can use.
     *
     * @param item stands in for the reference: its name is the reference as it is written, and its picture is that of
     *     the item, or text as long as the group or the part
     * @param itemLength the length of the item that a part belongs to
     * @param variableLength whether the length of a part comes from an item
     */
    record Operand(SourceItem item, Limits.Place place, Kind kind, int itemLength, boolean variableLength) {}

    /** An item of a record as it is laid out. */
    private static final class Node {
        final String name;
        final Node parent;
        final String record;
        final int offset;
        int size;
        int occurs;
        Optional<Picture> picture = Optional.empty();
        List<SourceConditionName> conditionNames = List.of();

        Node(String name, Node parent, String record, int offset) {
            this.name = name;
            this.parent = parent;
            this.record = record;
            this.offset = offset;
        }

        boolean isNamed() {
            return !name.isEmpty() && !name.equalsIgnoreCase("FILLER");
        }

        /** The named groups around it, the nearest first. */
        List<String> qualifiers() {
            List<String> chain = new ArrayList<>();
            for (Node around = parent; around != null; around = around.parent) {
                if (around.isNamed()) {
                    chain.add(around.name);
                }
            }
            return chain;
        }

        /** The tables it lies in, itself included, the outermost first. */
        List<Node> tables() {
            List<Node> tables = new ArrayList<>();
            for (Node node = this; node != null; node = node.parent) {
                if (node.occurs > 0) {
                    tables.addFirst(node);
                }
            }
            return tables;
        }
    }

    /**
     * An item that gives subscripts, starts and lengths.
     *
     * @param written the item as a reference, an element with its subscript
     * @param plain what GnuCOBOL reads from it as a subscript or start on its own. It reads each byte of a plain item
     *     as its distance from 0. An element it reads as if it had a sign, and a last byte that is no digit, no digit
     *     with a negative sign and no space turns into 0, in the element too
     * @param behind what it reads from it with a literal behind it, and as a length: a byte that is no digit counts as
     *     0
     */
    private record Index(String written, long plain, long behind) {}

    private final Choices choices;
    private final Program program;
    /** How often a subscript, start or length lies outside its item or table on purpose. */
    private final int strays;
    private final List<Node> named = new ArrayList<>();
    /** Plain items whose parts can be taken. */
    private final List<Node> plain = new ArrayList<>();
    /** Names that items in groups have, to be given again. */
    private final List<String> childNames = new ArrayList<>();
    private final List<String> recordNames = new ArrayList<>();
    private final List<Integer> recordSizes = new ArrayList<>();
    private final List<Index> indexes = new ArrayList<>();
    private final List<SourceItem> indexEntries = new ArrayList<>();

    Records(Choices choices, Profile profile, Program program) {
        this.choices = choices;
        this.program = program;
        this.strays = profile == Profile.REALISTIC ? 40 : 5;
    }

    /** The index items, to be written after everything else. */
    List<SourceItem> indexes() {
        return List.copyOf(indexEntries);
    }

    // Records

    /** Draws a record and its redefinitions at level 01, and gives their entries in order. */
    List<SourceItem> record() {
        String name = program.newName();
        recordNames.add(name);
        int index = recordSizes.size();
        recordSizes.add(0);
        List<SourceItem> entries = new ArrayList<>();
        int size = 0;
        int redefinitions = choices.oneIn(3) ? choices.between(1, 2) : 0;
        for (int i = 0; i <= redefinitions; i++) {
            String own = i == 0 ? name : program.newName();
            Node node = new Node(own, null, name, 0);
            entries.add(levelOne(node, i == 0 ? Optional.empty() : Optional.of(name)));
            size = Math.max(size, node.size);
        }
        recordSizes.set(index, size);
        return entries;
    }

    private SourceItem levelOne(Node node, Optional<String> redefines) {
        if (node.isNamed()) {
            named.add(node);
        }
        boolean redefinition = redefines.isPresent();
        if (choices.oneIn(5)) {
            return elementary(node, "01", redefines, Optional.empty(), redefinition, false);
        }
        List<SourceItem> items = children(node, 1, 1, 0, false, redefinition);
        Optional<Term> value = Optional.empty();
        if (!redefinition && choices.oneIn(8) && !hasValue(items)) {
            value = Optional.of(groupValue(node.size));
        }
        return withNames(node, new SourceItem("01", node.name, redefines, Optional.empty(), value, Optional.empty(),
                items, List.of(), groupWording(), program.looks(4)));
    }

    /**
     * The items one level below a group, laid out from the first byte of the group on.
     *
     * @param level the level number of the group
     * @param depth how many groups stand around the items
     * @param tables how many tables stand around them
     * @param valued whether a group around them has a VALUE, which leaves no room for one of theirs
     * @param redefinition whether they lie in a redefinition, where a VALUE means nothing
     */
    private List<SourceItem> children(
            Node group, int level, int depth, int tables, boolean valued, boolean redefinition) {
        int own = Math.min(49 - (MAX_DEPTH - depth), level + choices.pick(List.of(1, 1, 2, 3, 4, 5, 9)));
        String written = own < 10 && choices.oneIn(3) ? String.valueOf(own) : String.format(Locale.ROOT, "%02d", own);
        List<SourceItem> items = new ArrayList<>();
        int offset = group.offset;
        for (int i = choices.between(1, depth == 1 ? 5 : 3); i > 0; i--) {
            Node node = new Node(childName(group), group, group.record, offset);
            SourceItem item = child(node, written, own, depth, tables, valued, redefinition);
            items.add(item);
            offset += node.size * Math.max(1, node.occurs);
            if (node.occurs == 0 && node.isNamed() && choices.oneIn(8)) {
                for (int j = choices.oneIn(3) ? 2 : 1; j > 0; j--) {
                    items.add(redefinition(node, written, own, depth, tables));
                }
            }
        }
        group.size = offset - group.offset;
        return items;
    }

    private SourceItem child(
            Node node, String written, int level, int depth, int tables, boolean valued, boolean redefinition) {
        if (node.isNamed()) {
            named.add(node);
        }
        Optional<SourceItem.Occurs> occurs = Optional.empty();
        if (tables < MAX_TABLES && choices.oneIn(4)) {
            node.occurs = choices.oneIn(6) ? 1 : choices.between(2, 5);
            occurs = Optional.of(new SourceItem.Occurs(node.occurs, choices.oneIn(2)));
        }
        int inside = tables + (occurs.isPresent() ? 1 : 0);
        if (!node.name.isEmpty() && depth + 1 < MAX_DEPTH && choices.oneIn(3)) {
            boolean value = !valued && !redefinition && choices.oneIn(6);
            List<SourceItem> items = children(node, level, depth + 1, inside, valued || value, redefinition);
            Optional<Term> groupValue =
                    value && !hasValue(items) ? Optional.of(groupValue(node.size)) : Optional.empty();
            return withNames(node, new SourceItem(written, node.name, Optional.empty(), Optional.empty(), groupValue,
                    occurs, items, List.of(), groupWording(), program.looks(6)));
        }
        return elementary(node, written, Optional.empty(), occurs, redefinition, valued);
    }

    /** A group, now and then with condition names, which test it as text. */
    private SourceItem withNames(Node node, SourceItem group) {
        if (!node.isNamed() || !choices.oneIn(8)) {
            return group;
        }
        SourceItem asText = new SourceItem(group.level(), node.name, Picture.plainText(node.size), Optional.empty(),
                List.of(), group.wording(), List.of());
        node.conditionNames = program.conditionNames(asText);
        return group.withConditionNames(node.conditionNames);
    }

    /** An item that redefines the one in front of it, and is no larger. */
    private SourceItem redefinition(Node original, String written, int level, int depth, int tables) {
        Node node = new Node(program.newName(), original.parent, original.record, original.offset);
        childNames.add(node.name);
        named.add(node);
        if (depth + 1 < MAX_DEPTH && original.size > 1 && choices.oneIn(3)) {
            if (choices.oneIn(2)) {
                return split(node, original, written, level, depth);
            }
            for (int attempt = 0; attempt < 3; attempt++) {
                int before = named.size();
                List<SourceItem> items = children(node, level, depth + 1, tables, true, true);
                if (node.size <= original.size) {
                    return new SourceItem(written, node.name, Optional.of(original.name), Optional.empty(),
                            Optional.empty(), Optional.empty(), items, List.of(), groupWording(), program.looks(6));
                }
                named.subList(before, named.size()).clear();
            }
        }
        Picture picture = picture(original.size);
        node.picture = Optional.of(picture);
        node.size = picture.length();
        return entry(node, written, Optional.of(original.name), Optional.empty(), picture, Optional.empty());
    }

    /**
     * A group that redefines the item in front of it with items that fill it exactly, as an amount is split into
     * its whole part and its cents.
     */
    private SourceItem split(Node node, Node original, String written, int level, int depth) {
        int own = Math.min(49 - (MAX_DEPTH - depth - 1), level + choices.pick(List.of(1, 2, 5)));
        String below = String.format(Locale.ROOT, "%02d", own);
        List<SourceItem> items = new ArrayList<>();
        int offset = original.offset;
        int left = original.size;
        while (left > 0) {
            int length = items.size() == 2 || choices.oneIn(3) ? left : choices.between(1, left);
            Node piece = new Node(childName(node), node, node.record, offset);
            if (piece.isNamed()) {
                named.add(piece);
            }
            Picture picture = exactly(length);
            piece.picture = Optional.of(picture);
            piece.size = length;
            items.add(entry(piece, below, Optional.empty(), Optional.empty(), picture, Optional.empty()));
            offset += length;
            left -= length;
        }
        node.size = original.size;
        return new SourceItem(written, node.name, Optional.of(original.name), Optional.empty(), Optional.empty(),
                Optional.empty(), items, List.of(), groupWording(), program.looks(6));
    }

    /** Text, or a number if it is short enough, of exactly {@code length} bytes. */
    Picture exactly(int length) {
        Picture.Form form = choices.oneIn(2) ? Picture.Form.COUNTED : choices.pick(Picture.FORMS);
        if (length > MAX_DIGITS || choices.oneIn(2)) {
            return new Picture(true, length, 0, false, false, form);
        }
        int scale = choices.oneIn(2) ? 0 : choices.between(1, length);
        return new Picture(false, length - scale, scale, !choices.oneIn(3), false, form);
    }

    /** @param valued whether a group around it has a VALUE */
    private SourceItem elementary(Node node, String written, Optional<String> redefines,
            Optional<SourceItem.Occurs> occurs, boolean redefinition, boolean valued) {
        Picture picture = picture(choices.oneIn(10) ? 60 : 16);
        node.picture = Optional.of(picture);
        node.size = picture.length();
        boolean filler = !node.isNamed();
        Optional<Term> value = Optional.empty();
        // GnuCOBOL ignores a VALUE in a redefinition, so there it is rare.
        if (!valued && (redefinition ? choices.oneIn(10) : choices.below(3) < (filler ? 2 : 1))) {
            value = Optional.of(program.value(picture));
        }
        return entry(node, written, redefines, occurs, picture, value);
    }

    private SourceItem entry(Node node, String written, Optional<String> redefines,
            Optional<SourceItem.Occurs> occurs, Picture picture, Optional<Term> value) {
        SourceItem item = new SourceItem(written, node.name, redefines, Optional.of(picture), value, occurs, List.of(),
                List.of(), program.wording(), program.looks(10));
        if (node.isNamed() && choices.oneIn(5)) {
            node.conditionNames = program.conditionNames(item);
            return item.withConditionNames(node.conditionNames);
        }
        return item;
    }

    /** A group is written without a USAGE. */
    private SourceItem.Wording groupWording() {
        SourceItem.Wording wording = program.wording();
        return new SourceItem.Wording(wording.order(), wording.picture(), wording.value(), "");
    }

    private static boolean hasValue(List<SourceItem> items) {
        return items.stream().anyMatch(item -> item.value().isPresent() || hasValue(item.items()));
    }

    /** A text no longer than the group, or SPACE or ZERO. */
    private Term groupValue(int size) {
        if (choices.oneIn(3)) {
            return new Term.Figurative(choices.pick(List.of("SPACE", "SPACES", "ZERO", "ZEROS")));
        }
        StringBuilder text = new StringBuilder();
        for (int i = choices.between(1, Math.min(size, 30)); i > 0; i--) {
            text.append(choices.pick("ABCXYZ0123456789 -*"));
        }
        return new Term.Text(text.toString(), '"');
    }

    /** A picture no longer than {@code most}, of text or of a number with at most 18 digits. */
    private Picture picture(int most) {
        Picture.Form form = choices.oneIn(2) ? Picture.Form.COUNTED : choices.pick(Picture.FORMS);
        if (choices.oneIn(2)) {
            return new Picture(true, choices.between(1, Math.min(most, choices.oneIn(3) ? most : 8)), 0, false,
                    false, form);
        }
        int digits = choices.between(1, Math.min(most, choices.oneIn(4) ? MAX_DIGITS : 6));
        int scale = choices.oneIn(2) ? 0 : choices.between(1, digits);
        boolean idlePoint = scale == 0 && choices.oneIn(6);
        return new Picture(false, digits - scale, scale, !choices.oneIn(3), idlePoint, form);
    }

    /**
     * A new name, or now and then the name of an item in another group. No two items get the same name and the same
     * groups around them, and no item gets the name of a group around it.
     */
    private String childName(Node group) {
        if (!childNames.isEmpty() && choices.oneIn(3)) {
            String name = choices.pick(childNames);
            List<String> chain = new Node("", group, group.record, 0).qualifiers();
            boolean clashes = chain.contains(name) || named.stream()
                    .anyMatch(other -> other.name.equals(name) && other.qualifiers().equals(chain));
            if (!clashes) {
                return name;
            }
        }
        if (choices.oneIn(10)) {
            return choices.oneIn(2) ? "FILLER" : "";
        }
        String name = program.newName();
        childNames.add(name);
        return name;
    }

    /** Takes in a plain item, so that parts of it can be drawn. */
    void plain(SourceItem item) {
        if (item.name().length() > LONGEST_NAME) {
            return;
        }
        Node node = new Node(item.name(), null, item.name(), 0);
        node.picture = Optional.of(item.picture());
        node.size = item.picture().length();
        plain.add(node);
    }

    private int sizeOf(String record) {
        int index = recordNames.indexOf(record);
        return index < 0 ? plain.stream().filter(node -> node.record.equals(record)).findFirst().orElseThrow().size
                : recordSizes.get(index);
    }

    // References

    /** A reference to an item of a record, or to a part of a plain item, if one turns up. */
    Optional<Operand> operand() {
        boolean ofPlain = named.isEmpty() || !plain.isEmpty() && choices.oneIn(4);
        if (ofPlain && plain.isEmpty()) {
            return Optional.empty();
        }
        Node node = choices.pick(ofPlain ? plain : named);
        Optional<String> name = ofPlain ? Optional.of(node.name) : qualified(node);
        if (name.isEmpty()) {
            return Optional.empty();
        }
        List<Node> tables = node.tables();
        int recordSize = sizeOf(node.record);
        for (int attempt = 0; attempt < 4; attempt++) {
            Optional<Operand> drawn = operand(node, name.get(), tables, recordSize, ofPlain);
            if (drawn.isPresent()) {
                return drawn;
            }
        }
        return Optional.empty();
    }

    private Optional<Operand> operand(Node node, String name, List<Node> tables, int recordSize, boolean ofPlain) {
        long offset = node.offset;
        List<String> subscripts = new ArrayList<>();
        for (Node table : tables) {
            long subscript = stray() ? choices.pick(List.of(0, table.occurs + 1, -1, 2 * table.occurs + 1))
                    : choices.between(1, table.occurs);
            Optional<String> written = subscript(subscript, table.occurs);
            if (written.isEmpty()) {
                return Optional.empty();
            }
            subscripts.add(written.get());
            offset += (subscript - 1) * table.size;
        }
        if (offset < 0 || offset + node.size > recordSize) {
            return Optional.empty();
        }
        String reference = subscripts.isEmpty() ? name : name + "(" + String.join(" ", subscripts) + ")";
        int length = node.size;
        if (ofPlain || choices.oneIn(5)) {
            return part(node, reference, (int) offset, recordSize);
        }
        Picture picture = node.picture.orElse(Picture.plainText(length));
        Kind kind = node.picture.isPresent() ? Kind.ELEMENTARY : Kind.GROUP;
        List<SourceConditionName> names = node.conditionNames.stream()
                .map(conditionName -> conditionName.named(
                        subscripts.isEmpty() ? conditionName.name()
                                : conditionName.name() + "(" + String.join(" ", subscripts) + ")"))
                .toList();
        SourceItem item = new SourceItem("01", reference, picture, Optional.empty(), names, SourceItem.Wording.PLAIN,
                List.of());
        return Optional.of(new Operand(item, new Limits.Place(node.record, (int) offset, length, length,
                kind == Kind.GROUP, false, -1), kind, length, false));
    }

    /** A part of the item at {@code offset} that stays in its record. */
    private Optional<Operand> part(Node node, String reference, int offset, int recordSize) {
        int length = node.size;
        long start;
        long partLength;
        boolean open = choices.oneIn(4);
        // Where the record has bytes around the item, GnuCOBOL's address arithmetic decides what the part is.
        boolean room = length < recordSize;
        if (room ? choices.oneIn(Math.max(2, strays / 2)) : stray()) {
            start = offset > 0 && choices.oneIn(2)
                    ? choices.between(1 - offset, 0)
                    : choices.between(1 - offset, recordSize - offset);
            partLength = choices.oneIn(4) ? 0 : choices.between(1, recordSize - offset - (int) start + 1);
        } else {
            start = choices.between(1, length);
            partLength = choices.between(1, length - (int) start + 1);
        }
        if (open) {
            partLength = length - start + 1;
        }
        long firstByte = offset + start - 1;
        if (partLength < 0 || partLength > 0 && (firstByte < 0 || firstByte + partLength > recordSize)) {
            return Optional.empty();
        }
        // Literals have to lie in the item.
        boolean startLiteral = start >= 1 && start <= length && choices.below(3) < 2;
        boolean lengthLiteral = !open && partLength >= 1 && partLength <= length
                && (!startLiteral || start + partLength - 1 <= length) && choices.below(3) < 2;
        Optional<String> from = startLiteral ? Optional.of(String.valueOf(start)) : index(start, false);
        Optional<String> taking = open ? Optional.of("")
                : lengthLiteral ? Optional.of(String.valueOf(partLength)) : index(partLength, true);
        if (from.isEmpty() || taking.isEmpty()) {
            return Optional.empty();
        }
        String written = reference + "(" + from.get() + ":" + taking.get() + ")";
        boolean variable = open ? !startLiteral : !lengthLiteral;
        int longest = startLiteral && variable ? length - (int) start + 1 : -1;
        SourceItem item = new SourceItem("01", written, Picture.plainText((int) Math.max(1, partLength)),
                Optional.empty(), List.of(), SourceItem.Wording.PLAIN, List.of());
        int first = partLength == 0 ? 0 : offset + (int) start - 1;
        return Optional.of(new Operand(item, new Limits.Place(node.record, first, (int) partLength, length, false,
                variable, longest), Kind.PART, length, variable));
    }

    /** A qualified name that fits the item alone, if there is one. */
    private Optional<String> qualified(Node node) {
        List<String> chain = node.qualifiers();
        List<Node> same = named.stream().filter(other -> other.name.equals(node.name)).toList();
        for (int attempt = 0; attempt < 6; attempt++) {
            List<String> qualifiers = new ArrayList<>();
            int chance = same.size() == 1 ? 4 : 2;
            for (String around : chain) {
                if (attempt == 5 || choices.oneIn(chance)) {
                    qualifiers.add(around);
                }
            }
            if (same.stream().filter(other -> isSubsequence(qualifiers, other.qualifiers())).count() == 1) {
                StringBuilder written = new StringBuilder(node.name);
                qualifiers.forEach(around -> written.append(choices.oneIn(3) ? " IN " : " OF ").append(around));
                return Optional.of(written.toString());
            }
        }
        return Optional.empty();
    }

    private static boolean isSubsequence(List<String> part, List<String> whole) {
        int found = 0;
        for (String name : whole) {
            if (found < part.size() && part.get(found).equals(name)) {
                found++;
            }
        }
        return found == part.size();
    }

    private boolean stray() {
        return choices.oneIn(strays);
    }

    /** A subscript that GnuCOBOL reads as {@code value}: a literal, an index item, one with a literal added. */
    private Optional<String> subscript(long value, int occurs) {
        if (value >= 1 && value <= occurs && choices.oneIn(2)) {
            return Optional.of(String.valueOf(value));
        }
        return index(value, false);
    }

    /**
     * An index item, or one with a literal added, that GnuCOBOL reads as {@code value}.
     *
     * @param asLength whether it is the length of a part, for which a bare item is read like one behind a sign
     */
    private Optional<String> index(long value, boolean asLength) {
        if (!indexes.isEmpty() && choices.oneIn(2)) {
            Index index = choices.pick(indexes);
            long added = value - index.behind();
            return Optional.of(index.written() + (added < 0 ? " - " + -added : " + " + added));
        }
        for (Index index : indexes) {
            if ((asLength ? index.behind() : index.plain()) == value) {
                return Optional.of(index.written());
            }
        }
        return newIndex(value, asLength).map(Index::written);
    }

    /** A new index item that GnuCOBOL reads as {@code value}, if there is room for one and a way to write it. */
    private Optional<Index> newIndex(long value, boolean asLength) {
        if (indexEntries.size() >= MAX_INDEXES) {
            return Optional.empty();
        }
        // GnuCOBOL reads an element that stands alone in another way than a plain item, as Index says.
        boolean element = choices.oneIn(4);
        int digits;
        Term content;
        long plain;
        long behind;
        if (value >= 0 && value <= 99 && (asLength || !choices.oneIn(strays == 5 ? 2 : 10))) {
            digits = value <= 9 && choices.oneIn(2) ? 1 : 2;
            content = new Term.Number(String.valueOf(value));
            plain = value;
            behind = value;
        } else if (!asLength && element && value >= 10 && value <= 90 && value % 10 == 0) {
            // The last byte is no digit, so it turns into 0.
            digits = 2;
            content = new Term.Text(value / 10 + String.valueOf(choices.pick(REPAIRED)), '"');
            plain = value;
            behind = value;
        } else if (!asLength && element && value < 0 && value >= -99 && value % 10 != 0) {
            // The last byte is a digit with a negative sign. Behind a literal it counts as 0.
            long tens = -value / 10;
            digits = tens == 0 ? 1 : 2;
            content = new Term.Text((tens == 0 ? "" : String.valueOf(tens)) + (char) ('p' - value % 10), '"');
            plain = value;
            behind = tens * 10;
        } else if (!asLength && element && value == -16) {
            digits = 1;
            content = new Term.Text(" ", '"');
            plain = value;
            behind = 0;
        } else if (!asLength && !element && value >= 10 && value <= 99 && value % 10 <= 5) {
            // The last byte is one of :;<=>? and stands for 10 to 15.
            long tens = value / 10 - 1;
            digits = 2;
            content = new Term.Text(tens + String.valueOf((char) ('0' + 10 + value % 10)), '"');
            plain = value;
            behind = tens * 10;
        } else if (!asLength && !element && value < 0 && value >= -BELOW_ZERO.length()) {
            digits = 1;
            content = new Term.Text(String.valueOf(BELOW_ZERO.charAt((int) -value - 1)), '"');
            plain = value;
            behind = 0;
        } else if (value >= 1 && value <= 9) {
            // Only the lower 32 bits count.
            digits = 10;
            content = new Term.Number(String.valueOf(4294967296L + value));
            plain = value;
            behind = value;
        } else {
            return Optional.empty();
        }
        String name = program.indexName();
        Picture picture = Picture.plainNumber(digits, 0, false);
        String written = name;
        if (element) {
            // An element of a table whose elements all hold the value.
            String elementName = program.indexName();
            int count = choices.between(1, 3);
            Optional<SourceItem.Occurs> occurs = Optional.of(new SourceItem.Occurs(count, choices.oneIn(2)));
            SourceItem entry = new SourceItem(choices.oneIn(3) ? "5" : "05", elementName, Optional.empty(),
                    Optional.of(picture), Optional.of(content), occurs, List.of(), List.of(), program.wording(),
                    program.looks(8));
            indexEntries.add(new SourceItem("01", name, Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), List.of(entry), List.of(), groupWording(), program.looks(4)));
            written = elementName + "(" + choices.between(1, count) + ")";
        } else {
            String level = choices.oneIn(2) ? "77" : "01";
            indexEntries.add(new SourceItem(level, name, picture, Optional.of(content), List.of(), program.wording(),
                    program.looks(8)));
        }
        Index index = new Index(written, plain, behind);
        indexes.add(index);
        return Optional.of(index);
    }
}
