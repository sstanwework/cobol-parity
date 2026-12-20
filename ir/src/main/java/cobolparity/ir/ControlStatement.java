package cobolparity.ir;

/** A statement that only says where the run goes on. */
public sealed interface ControlStatement extends Statement permits Perform, InlinePerform, GoTo, GoToDepending, Exit {}
