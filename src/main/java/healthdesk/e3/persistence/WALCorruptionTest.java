
package healthdesk.e3.persistence;

import java.nio.file.Files;
import java.nio.file.Path;

public class WALCorruptionTest {

    public static void main(String[] args) throws Exception {

        Path directory = Path.of("data", "wal-edge-tests");
        Files.createDirectories(directory);

        testMissingFile(directory);
        testEmptyFile(directory);
        testMalformedRecord(directory);
        testInvalidLSN(directory);
        testInvalidOperation(directory);
        testInvalidBase64(directory);
        testIncompleteFinalRecord(directory);
        testOutOfOrderLSN(directory);

        System.out.println("\nALL WAL CORRUPTION TESTS PASSED");
    }

    private static void expectIOException(
            Path file, String name) throws Exception {

        WALManager manager = new WALManager(
                new LSNManager(), file);

        try {
            manager.readAllRecords();
            throw new AssertionError(name + " FAILED");
        } catch (java.io.IOException expected) {
            System.out.println(name + " PASSED");
        }
    }

    private static void testMissingFile(Path directory)
            throws Exception {

        Path file = directory.resolve("missing.log");
        Files.deleteIfExists(file);

        WALManager manager = new WALManager(
                new LSNManager(), file);

        if (!manager.readAllRecords().isEmpty()) {
            throw new AssertionError("Missing WAL FAILED");
        }

        System.out.println("Missing WAL PASSED");
    }

    private static void testEmptyFile(Path directory)
            throws Exception {

        Path file = directory.resolve("empty.log");
        Files.writeString(file, "");

        WALManager manager = new WALManager(
                new LSNManager(), file);

        if (!manager.readAllRecords().isEmpty()) {
            throw new AssertionError("Empty WAL FAILED");
        }

        System.out.println("Empty WAL PASSED");
    }

    private static void testMalformedRecord(Path directory)
            throws Exception {

        Path file = directory.resolve("malformed.log");
        Files.writeString(file, "1|PUT|INVALID\n");

        expectIOException(file, "Malformed record");
    }

    private static void testInvalidLSN(Path directory)
            throws Exception {

        Path file = directory.resolve("lsn.log");
        Files.writeString(file, "abc|PUT|UEFUSUVOVC1QMTAx|QWJoaW5hdg==\n");

        expectIOException(file, "Invalid LSN");
    }

    private static void testInvalidOperation(Path directory)
            throws Exception {

        Path file = directory.resolve("operation.log");
        Files.writeString(file, "1|UPDATE|UEFUSUVOVC1QMTAx|QWJoaW5hdg==\n");

        expectIOException(file, "Invalid operation");
    }

    private static void testInvalidBase64(Path directory)
            throws Exception {

        Path file = directory.resolve("base64.log");
        Files.writeString(file, "1|PUT|%%%|QWJoaW5hdg==\n");

        expectIOException(file, "Invalid Base64");
    }

    private static void testIncompleteFinalRecord(Path directory)
            throws Exception {

        Path file = directory.resolve("incomplete.log");

        Files.writeString(
                file,
                "1|PUT|UEFUSUVOVC1QMTAx|QWJoaW5hdg==\n"
                        + "2|PUT|UEFUSUVOVC1QMTAy");

        expectIOException(file, "Incomplete final record");
    }

    private static void testOutOfOrderLSN(Path directory)
            throws Exception {

        Path file = directory.resolve("out-of-order.log");

        Files.writeString(
                file,
                "2|PUT|UEFUSUVOVC1QMTAx|QWJoaW5hdg==\n"
                        + "1|PUT|UEFUSUVOVC1QMTAy|UHJpeWE=\n");

        WALManager manager = new WALManager(
                new LSNManager(), file);

        var records = manager.readAllRecords();

        if (records.size() == 2
                && records.get(0).getLsn() == 2
                && records.get(1).getLsn() == 1) {

            System.out.println(
                    "Out-of-order LSN accepted by current reader (OBSERVED)");

        } else {
            throw new AssertionError("Unexpected WAL read result");
        }
    }
}
