package cobolparity.ir;

/**
 * A paragraph or section that a statement names. The front end has found out which one it is.
 *
 * @param index its position in {@link Program#procedures()}
 */
public record ProcedureReference(int index) {
    public ProcedureReference {
        if (index < 0) {
            throw new IllegalArgumentException("index " + index);
        }
    }
}
