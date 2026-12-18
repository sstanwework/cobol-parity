package cobolparity.oracle;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The three facts that identify the reference GnuCOBOL.
 *
 * @param ubuntu {@code VERSION_ID} in {@code /etc/os-release}
 * @param packageVersion the version of the {@code gnucobol3} package
 * @param cobcVersionLine the first line of {@code cobc --version}
 */
record OracleVersions(String ubuntu, String packageVersion, String cobcVersionLine) {
    private static final String UBUNTU = "ubuntu.version-id";
    private static final String PACKAGE = "gnucobol3.package-version";
    private static final String COBC = "cobc.version-line";

    /** The versions pinned in oracle/oracle.lock. */
    static OracleVersions locked() {
        try (InputStream in = OracleVersions.class.getResourceAsStream("oracle.lock")) {
            if (in == null) {
                throw new OracleException("oracle.lock is missing from the class path");
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new OracleException("cannot read oracle.lock", e);
        }
    }

    /** Reads {@code key=value} lines. Each key must appear once, and no others may appear. */
    static OracleVersions parse(String text) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : text.lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals < 1 || equals == line.length() - 1) {
                throw new OracleException("oracle.lock: not a key=value line: " + line);
            }
            String key = line.substring(0, equals);
            if (values.put(key, line.substring(equals + 1)) != null) {
                throw new OracleException("oracle.lock: " + key + " appears twice");
            }
        }
        OracleVersions versions =
                new OracleVersions(take(values, UBUNTU), take(values, PACKAGE), take(values, COBC));
        if (!values.isEmpty()) {
            throw new OracleException("oracle.lock: unknown key " + values.keySet().iterator().next());
        }
        return versions;
    }

    private static String take(Map<String, String> values, String key) {
        String value = values.remove(key);
        if (value == null) {
            throw new OracleException("oracle.lock: " + key + " is missing");
        }
        return value;
    }

    /** Fails if {@code live} differs, naming the pinned and the live value of every difference. */
    void requireSameAs(OracleVersions live, String target) {
        List<String> differences = new ArrayList<>();
        compare(differences, UBUNTU, ubuntu, live.ubuntu);
        compare(differences, PACKAGE, packageVersion, live.packageVersion);
        compare(differences, COBC, cobcVersionLine, live.cobcVersionLine);
        if (!differences.isEmpty()) {
            throw new OracleException("GnuCOBOL on " + target + " is not the pinned reference: "
                    + String.join("; ", differences));
        }
    }

    private static void compare(List<String> differences, String key, String pinned, String live) {
        if (!pinned.equals(live)) {
            differences.add(key + " is [" + live + "] but oracle/oracle.lock pins [" + pinned + "]");
        }
    }
}
