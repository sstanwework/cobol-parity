/**
 * The typed intermediate representation that the front end emits and the engine executes.
 *
 * <p>Only records and sealed interfaces live here, with no behaviour. Source line numbers are
 * 1-based physical lines of the program text.
 *
 * <p>Text taken from source keeps its bytes exactly: every {@code char} in an IR string is
 * one source byte (the ISO-8859-1 mapping). Encode with ISO-8859-1 to get the bytes back. No
 * charset conversion happens between source and output.
 */
package cobolparity.ir;
