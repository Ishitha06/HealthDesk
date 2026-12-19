
package healthdesk.integration;

import healthdesk.e2.processing.RequestProcessor;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public class InServiceDeletionTest {

    private static RequestProcessor createProcessor(
            Path walPath, Path snapshotDirectory) {

        return new RequestProcessor(
                new ConcurrencyManager(),
                new MemQueue(),
                new PersistenceCoordinator(
                        walPath, snapshotDirectory
                )
        );
    }

    private static void check(
            boolean condition, String message) {

        if (!condition) {
            throw new AssertionError(message);
        }

        System.out.println("[PASS] " + message);
    }

    private static void success(
            String response, String operation) {

        check(
                response != null && response.startsWith("SUCCESS|"),
                operation + ": " + response
        );
    }

    public static void main(String[] args) throws Exception {

        Path directory =
                Files.createTempDirectory("healthdesk-inservice-test-");

        Path walPath = directory.resolve("wal.log");
        Path snapshots = directory.resolve("snapshots");

        try {
            RequestProcessor processor =
                    createProcessor(walPath, snapshots);

            success(
                    processor.process("REGISTER|P201|Patient1|General"),
                    "Register P201"
            );

            success(
                    processor.process("REGISTER|P202|Patient2|General"),
                    "Register P202"
            );

            success(
                    processor.process("REGISTER|P203|Patient3|General"),
                    "Register P203"
            );

            // P201 becomes IN_SERVICE.
            success(
                    processor.process("NEXT_TOKEN|General"),
                    "Start serving P201"
            );

            String before =
                    processor.process("STATUS|General");

            check(
                    before.contains("Waiting count: 2"),
                    "Waiting count is 2 before deletion"
            );

            // Delete the IN_SERVICE patient.
            success(
                    processor.process("DELETE|P201"),
                    "Delete IN_SERVICE patient P201"
            );

            String after =
                    processor.process("STATUS|General");

            check(
                    after.contains("Waiting count: 2"),
                    "Waiting count remains 2"
            );

            check(
                    after.contains("Serving token: 1"),
                    "Serving token remains 1"
            );

            // Verify the remaining patients can still be served.
            success(
                    processor.process("NEXT_TOKEN|General"),
                    "Advance to P202"
            );

            String nextStatus =
                    processor.process("STATUS|General");

            check(
                    nextStatus.contains("Waiting count: 1"),
                    "Waiting count becomes 1 after serving P202"
            );

            // Verify deletion survives restart.
            processor = null;

            RequestProcessor recovered =
                    createProcessor(walPath, snapshots);

            check(
                    recovered.process("DELETE|P201")
                            .startsWith("ERROR|"),
                    "P201 remains deleted after restart"
            );

            check(
                    recovered.process("STATUS|General")
                            .contains("Waiting count: 1"),
                    "Queue count remains correct after restart"
            );

            System.out.println("---------------------------------");
            System.out.println("ALL IN-SERVICE DELETION TESTS PASSED");

        } finally {
            try (var paths = Files.walk(directory)) {
                paths.sorted(Comparator.reverseOrder())
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                        });
            }
        }
    }
}
