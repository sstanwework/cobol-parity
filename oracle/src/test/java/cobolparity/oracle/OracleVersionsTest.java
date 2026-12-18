package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The gate in front of every oracle test, checked with a stand-in for the Linux system. */
class OracleVersionsTest {
    private static final OracleVersions PINNED = new OracleVersions("24.04", "3.1.2-5.1ubuntu1", "cobc (GnuCOBOL) 3.1.2.0");

    /** Answers the three version queries with fixed values. */
    private record FakeLinux(String ubuntu, String packageVersion, String cobc) implements Launcher {
        @Override
        public CommandResult run(List<String> command, byte[] stdin) {
            String answer;
            if (command.contains("/etc/os-release")) {
                answer = "NAME=\"Ubuntu\"\nVERSION_ID=\"" + ubuntu + "\"\nID=ubuntu\n";
            } else if (command.contains("dpkg-query")) {
                answer = packageVersion;
            } else {
                answer = cobc + "\nCopyright\n";
            }
            return new CommandResult(0, answer.getBytes(StandardCharsets.UTF_8), new byte[0]);
        }

        @Override
        public String target() {
            return "a fake system";
        }
    }

    @Test
    void theLockFileParses() {
        assertDoesNotThrow(OracleVersions::locked);
    }

    @Test
    void theSameVersionsAreAccepted() {
        assertDoesNotThrow(() ->
                Oracle.open(new FakeLinux("24.04", "3.1.2-5.1ubuntu1", "cobc (GnuCOBOL) 3.1.2.0"), PINNED));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "26.04 | 3.1.2-5.1ubuntu1 | cobc (GnuCOBOL) 3.1.2.0 | ubuntu.version-id is [26.04] but oracle/oracle.lock pins [24.04]",
        "24.04 | 3.2-1            | cobc (GnuCOBOL) 3.1.2.0 | gnucobol3.package-version is [3.2-1] but oracle/oracle.lock pins [3.1.2-5.1ubuntu1]",
        "24.04 | 3.1.2-5.1ubuntu1 | cobc (GnuCOBOL) 3.2.0   | cobc.version-line is [cobc (GnuCOBOL) 3.2.0] but oracle/oracle.lock pins [cobc (GnuCOBOL) 3.1.2.0]",
    })
    void aDifferenceFailsAndNamesBothValues(String ubuntu, String packageVersion, String cobc, String expected) {
        OracleException e = assertThrows(
                OracleException.class, () -> Oracle.open(new FakeLinux(ubuntu, packageVersion, cobc), PINNED));
        assertEquals("GnuCOBOL on a fake system is not the pinned reference: " + expected, e.getMessage());
    }

    @Test
    void aMissingCompilerFails() {
        Launcher withoutCobc = new Launcher() {
            @Override
            public CommandResult run(List<String> command, byte[] stdin) {
                return new CommandResult(127, new byte[0], "cobc: not found".getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public String target() {
                return "a fake system";
            }
        };
        OracleException e = assertThrows(OracleException.class, () -> Oracle.open(withoutCobc, PINNED));
        assertEquals(
                "GnuCOBOL is not available on a fake system: cat /etc/os-release gave exit code 127: cobc: not found",
                e.getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "a=1                                                                     | oracle.lock: ubuntu.version-id is missing",
        "ubuntu.version-id=1;ubuntu.version-id=2                                 | oracle.lock: ubuntu.version-id appears twice",
        "ubuntu.version-id=                                                      | oracle.lock: not a key=value line: ubuntu.version-id=",
        "ubuntu.version-id=1;gnucobol3.package-version=2;cobc.version-line=3;x=4 | oracle.lock: unknown key x",
    })
    void aMalformedLockFileFails(String lines, String expected) {
        OracleException e =
                assertThrows(OracleException.class, () -> OracleVersions.parse(lines.replace(';', '\n')));
        assertEquals(expected, e.getMessage());
    }
}
