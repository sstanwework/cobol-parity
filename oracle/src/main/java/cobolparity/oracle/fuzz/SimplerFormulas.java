package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** The ways to make a formula simpler, for {@link SimplerStatements} and {@link SimplerConditions}. */
final class SimplerFormulas {
    private SimplerFormulas() {}

    static boolean mentions(Term term, List<String> names) {
        return term instanceof Term.Item item && Reference.mentions(item.name(), names);
    }

    /** The formula without everything that mentions an item, if something is left. */
    static Optional<Formula> withoutItems(Formula formula, List<String> names) {
        if (formula instanceof Formula.Value value) {
            return mentions(value.term(), names) ? Optional.empty() : Optional.of(value);
        }
        List<Formula> parts = formula.parts().stream()
                .flatMap(part -> withoutItems(part, names).stream())
                .toList();
        if (parts.isEmpty()) {
            return Optional.empty();
        }
        // An operation that lost one side is the other side.
        return Optional.of(parts.size() < formula.parts().size() ? parts.getFirst() : formula.withParts(parts));
    }

    /** One formula for each part that can stand in the place of the whole it belongs to. */
    static List<Formula> withFewerTerms(Formula formula) {
        return variants(formula, Formula::parts);
    }

    /** One formula for each other way to write one of its terms. */
    static List<Formula> withOtherTerms(Formula formula, Function<Term, List<Term>> others) {
        return variants(formula, part -> part instanceof Formula.Value value
                ? others.apply(value.term()).stream().<Formula>map(Formula.Value::new).toList()
                : List.of());
    }

    /** All formulas in which one part, or the whole, is replaced. */
    private static List<Formula> variants(Formula formula, Function<Formula, List<Formula>> others) {
        List<Formula> variants = new ArrayList<>(others.apply(formula));
        for (int i = 0; i < formula.parts().size(); i++) {
            for (Formula other : variants(formula.parts().get(i), others)) {
                variants.add(formula.withParts(with(formula.parts(), i, other)));
            }
        }
        return variants;
    }

    /** The list with another element in one place. */
    static <T> List<T> with(List<T> list, int index, T element) {
        List<T> changed = new ArrayList<>(list);
        changed.set(index, element);
        return changed;
    }

    static Formula replaced(Formula formula, UnaryOperator<Term> terms) {
        return formula instanceof Formula.Value value
                ? new Formula.Value(terms.apply(value.term()))
                : formula.withParts(formula.parts().stream().map(part -> replaced(part, terms)).toList());
    }
}
