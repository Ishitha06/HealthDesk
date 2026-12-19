
package healthdesk.integration;

import healthdesk.e2.processing.RequestProcessor;
import healthdesk.e2.processing.ConcurrencyManager;
import healthdesk.e2.processing.PersistenceCoordinator;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public class EvictedPatientDeletionTest {

    private static RequestProcessor createProcessor(
            Path walPath,
            Path snapshotDirectory,
            MemQueue memQueue) {

        return new RequestProcessor(
                new ConcurrencyManager(),
                memQueue,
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
                Files.createTempDirectory("healthdesk-eviction-test-");

        Path walPath = directory.resolve("wal.log");
        Path snapshots = directory.resolve("snapshots");

        try {
            // Configure E1 with a capacity of two patients.
            MemQueue memQueue = new MemQueue(2, 3);

            RequestProcessor processor =
                    createProcessor(walPath, snapshots, memQueue);

            System.out.println("HealthDesk Evicted Patient Deletion Test");
            System.out.println("-----------------------------------------");

            // Register three patients.
            success(
                    processor.process("REGISTER|P301|Patient1|General"),
                    "Register P301"
            );

            success(
                    processor.process("REGISTER|P302|Patient2|General"),
                    "Register P302"
            );

            success(
                    processor.process("REGISTER|P303|Patient3|General"),
                    "Register P303"
            );

            // P301 should have been evicted from the capacity-2 LRU.
            check(
                    memQueue.getPatientCacheSize() == 2,
                    "LRU cache contains exactly two patients"
            );

            check(
                    memQueue.getPatient("P301") == null,
                    "P301 has been evicted from E1 cache"
            );

            // Delete P301 even though it is no longer in E1's cache.
            success(
                    processor.process("DELETE|P301"),
                    "Delete evicted patient P301"
            );

            // Verify the patient is absent from durable state.
            PersistenceCoordinator.RecoveredState state =
                    new PersistenceCoordinator(
                            walPath, snapshots
                    ).recover();

            check(
                    !state.getPatients().containsKey("P301"),
                    "P301 removed from persisted logical state"
            );

            // Verify the queue count.
            String status =
                    processor.process("STATUS|General");

            check(
                    status.contains("Waiting count: 2"),
                    "Waiting count decreases from 3 to 2"
            );

            // Restart using the same cache capacity.
            processor = null;

            MemQueue recoveredMemQueue = new MemQueue(2, 3);

            RequestProcessor recoveredProcessor =
                    createProcessor(
                            walPath,
                            snapshots,
                            recoveredMemQueue
                    );

            check(
                    recoveredMemQueue.getPatient("P301") == null,
                    "P301 is not restored into E1 after restart"
            );

            PersistenceCoordinator.RecoveredState recoveredState =
                    new PersistenceCoordinator(
                            walPath, snapshots
                    ).recover();

            check(
                    !recoveredState.getPatients().containsKey("P301"),
                    "P301 remains absent from E3 after restart"
            );

            check(
                    recoveredMemQueue.getPatientCacheSize() == 2,
                    "Remaining patients restore within LRU capacity"
            );

            check(
                    recoveredProcessor.process("STATUS|General")
                            .contains("Waiting count: 2"),
                    "Recovered queue waiting count is correct"
            );

            System.out.println("-----------------------------------------");
            System.out.println("ALL EVICTED PATIENT DELETION TESTS PASSED");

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

