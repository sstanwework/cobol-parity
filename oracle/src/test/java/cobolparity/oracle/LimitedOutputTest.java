package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Our side keeps as much output as GnuCOBOL's side keeps, and no more. */
class LimitedOutputTest {
    private static final String MESSAGE = "stopped at 33554432 bytes of output, the most that one run can write";

    @Test
    void theLimitIsGnuCobols() {
        assertEquals(32 << 20, Batch.MOST_OUTPUT);
    }

    @Test
    void oneByteLessThanTheLimitIsKept() {
        LimitedOutput output = new LimitedOutput();
        output.write(new byte[Batch.MOST_OUTPUT - 2], 0, Batch.MOST_OUTPUT - 2);
        output.write('A');
        assertEquals(Batch.MOST_OUTPUT - 1, output.size());
        assertEquals(MESSAGE, assertThrows(LimitedOutput.Exceeded.class, () -> output.write('B')).getMessage());
        assertEquals(Batch.MOST_OUTPUT - 1, output.size());
    }

    @Test
    void aWriteThatWouldReachTheLimitKeepsNothing() {
        LimitedOutput output = new LimitedOutput();
        output.write(new byte[10], 0, 10);
        byte[] rest = new byte[Batch.MOST_OUTPUT - 10];
        assertEquals(
                MESSAGE,
                assertThrows(LimitedOutput.Exceeded.class, () -> output.write(rest, 0, rest.length)).getMessage());
        assertEquals(10, output.size());
    }
}
