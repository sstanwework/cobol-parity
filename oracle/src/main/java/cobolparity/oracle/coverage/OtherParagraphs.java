package cobolparity.oracle.coverage;

import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceProcedure.Name;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Exit;
import cobolparity.oracle.generator.SourceStatement.GoTo;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.Statements;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** What a program would say if names of paragraphs, EXIT and the order of loops meant something else. */
final class OtherParagraphs {
    private OtherParagraphs() {}

    /** Every name without a qualifier means the paragraph of another section, if one has the same name. */
    static SourceProgram inAnotherSection(SourceProgram program) {
        return withNames(program, section -> name ->
                name.qualifier().isEmpty() ? anotherSection(program, name, section) : name);
    }

    /** The same for names with a qualifier. */
    static SourceProgram withAnotherQualifier(SourceProgram program) {
        return withNames(program, section -> name ->
                name.qualifier().isEmpty() ? name : anotherSection(program, name, name.section()));
    }

    /** The name with another section than {@code own}, or the same name if no other section has such a paragraph. */
    private static Name anotherSection(SourceProgram program, Name name, String own) {
        String section = "";
        boolean isInOwn = false;
        Optional<String> other = Optional.empty();
        for (SourceProcedure procedure : program.procedures()) {
            if (procedure.isSection()) {
                section = procedure.name();
            } else if (procedure.name().equalsIgnoreCase(name.name())) {
                if (section.equalsIgnoreCase(own)) {
                    isInOwn = true;
                } else if (other.isEmpty() && !section.isEmpty()) {
                    other = Optional.of(section);
                }
            }
        }
        return isInOwn && other.isPresent() ? new Name(name.name(), "OF " + other.get()) : name;
    }

    /** @param change gets the name of the section in which a name stands. It is empty in front of the first one */
    private static SourceProgram withNames(SourceProgram program, Function<String, UnaryOperator<Name>> change) {
        List<SourceProcedure> procedures = new ArrayList<>();
        String section = "";
        for (SourceProcedure procedure : program.procedures()) {
            if (procedure.isSection()) {
                section = procedure.name();
            }
            procedures.add(procedure.withStatements(withNames(procedure.statements(), change.apply(section))));
        }
        return program.withStatements(withNames(program.statements(), change.apply(""))).withProcedures(procedures);
    }

    private static List<SourceStatement> withNames(List<SourceStatement> statements, UnaryOperator<Name> change) {
        return Statements.changed(statements, statement -> Optional.of(switch (statement) {
            case Perform perform -> perform.withRange(change.apply(perform.first()), perform.last().map(change));
            case GoTo goTo -> goTo.withTargets(goTo.targets().stream().map(change).toList());
            default -> statement;
        }));
    }

    /** The item of VARYING moves fastest, and that of the last AFTER comes last. */
    static SourceLoop turnedAround(SourceLoop loop) {
        return loop instanceof SourceLoop.Varying varying
                ? new SourceLoop.Varying(varying.test(), varying.levels().reversed())
                : loop;
    }

    /** EXIT alone leaves the paragraph. */
    static SourceStatement leaves(SourceStatement statement) {
        return statement instanceof Exit exit && exit.part().isEmpty()
                ? new Exit("PARAGRAPH", exit.period(), exit.looks())
                : statement;
    }
}
