
package healthdesk.e3.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class SnapshotEdgeCaseTest {

    public static void main(String[] args) throws Exception {

        Path testDirectory = Path.of("data", "snapshot-edge-tests");
        Files.createDirectories(testDirectory);

        SnapshotManager manager = new SnapshotManager(testDirectory);

        testEmptySnapshot(manager, testDirectory);
        testInvalidHeader(manager, testDirectory);
        testInvalidLSN(manager, testDirectory);
        testMalformedRecord(manager, testDirectory);
        testInvalidBase64(manager, testDirectory);
        testDuplicateKeys(manager, testDirectory);
        testMissingSnapshot(manager, testDirectory);

        System.out.println("\nALL SNAPSHOT EDGE-CASE TESTS PASSED");
    }

    private static void expectIOException(
            SnapshotManager manager, Path file, String testName)
            throws Exception {

        try {
            manager.loadSnapshot(file);
            throw new AssertionError(testName + " FAILED");
        } catch (IOException expected) {
            System.out.println(testName + " PASSED");
        }
    }

    private static void testEmptySnapshot(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("empty.snap");
        Files.writeString(file, "");

        expectIOException(manager, file, "Empty snapshot");
    }

    private static void testInvalidHeader(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("header.snap");
        Files.writeString(file, "INVALID|1|5\n");

        expectIOException(manager, file, "Invalid header");
    }

    private static void testInvalidLSN(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("lsn.snap");
        Files.writeString(file, "SNAPSHOT|1|abc\n");

        expectIOException(manager, file, "Invalid LSN");
    }

    private static void testMalformedRecord(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("malformed.snap");
        Files.writeString(file, "SNAPSHOT|1|5\nINVALID|abc\n");

        expectIOException(manager, file, "Malformed record");
    }

    private static void testInvalidBase64(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("base64.snap");
        Files.writeString(file, "SNAPSHOT|1|5\nPUT|%%%|YWJj\n");

        expectIOException(manager, file, "Invalid Base64");
    }

    private static void testDuplicateKeys(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("duplicate.snap");

        String encodedKey = "UEFUSUVOVC1QMTAx";
        String firstValue = "QWJoaW5hdg==";
        String secondValue = "UHJpeWE=";

        Files.writeString(
                file,
                "SNAPSHOT|1|5\n"
                        + "PUT|" + encodedKey + "|" + firstValue + "\n"
                        + "PUT|" + encodedKey + "|" + secondValue + "\n");

        expectIOException(manager, file, "Duplicate keys");
    }

    private static void testMissingSnapshot(
            SnapshotManager manager, Path directory) throws Exception {

        Path file = directory.resolve("missing.snap");

        Files.deleteIfExists(file);

        expectIOException(manager, file, "Missing snapshot");
    }
}
