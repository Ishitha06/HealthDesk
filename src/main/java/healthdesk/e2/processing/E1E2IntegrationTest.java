
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

import java.nio.file.Files;
import java.nio.file.Path;

public class E1E2IntegrationTest {

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-e1e2-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory = testDirectory.resolve("snapshots");

        MemQueue memQueue = new MemQueue(100, 3);

        ConcurrencyManager concurrencyManager =
                new ConcurrencyManager();

        PersistenceCoordinator persistenceCoordinator =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        RequestProcessor processor =
                new RequestProcessor(
                        concurrencyManager,
                        memQueue,
                        persistenceCoordinator
                );

        System.out.println("===== E1-E2 INTEGRATION TEST =====");

        System.out.println("\nTEST 1: Patient Registration");
        String first = processor.process(
                "REGISTER|E1E2-P101|Ananya|General"
        );
        System.out.println(first);

        System.out.println("\nTEST 2: Second Patient Registration");
        String second = processor.process(
                "REGISTER|E1E2-P102|Ishitha|General"
        );
        System.out.println(second);

        System.out.println("\nTEST 3: Queue Status");
        String status = processor.process("STATUS|General");
        System.out.println(status);

        System.out.println("\nTEST 4: Advance Serving Token");
        String nextToken = processor.process("NEXT_TOKEN|General");
        System.out.println(nextToken);

        PatientRecord patient = memQueue.getPatient("E1E2-P101");

        String patientStatus = patient == null
                ? "Patient not found in E1 cache"
                : patient.getStatus();

        System.out.println("E1 Patient Status: " + patientStatus);

        System.out.println("\nTEST 5: Update Patient");
        String update = processor.process(
                "UPDATE|E1E2-P101|STATUS|COMPLETED"
        );
        System.out.println(update);

        System.out.println("\nTEST 6: Duplicate Registration");
        String duplicate = processor.process(
                "REGISTER|E1E2-P101|Ananya|General"
        );
        System.out.println(duplicate);

        System.out.println("\nTEST 7: Invalid Request");
        String invalid = processor.process("INVALID|E1E2-P103");
        System.out.println(invalid);

        System.out.println("\nTEST 8: Empty Request");
        String empty = processor.process("");
        System.out.println(empty);

        System.out.println("\nTEST 9: Missing Parameters");
        String missing = processor.process("REGISTER|E1E2-P103");
        System.out.println(missing);

        System.out.println("\nTEST 10: Empty Patient ID");
        String emptyId = processor.process(
                "REGISTER||Ananya|General"
        );
        System.out.println(emptyId);

        System.out.println("\nTEST 11: Invalid Update");
        String invalidUpdate = processor.process(
                "UPDATE|E1E2-P101|AGE|20"
        );
        System.out.println(invalidUpdate);

        boolean passed =
                first.startsWith("SUCCESS")
                        && second.startsWith("SUCCESS")
                        && status.startsWith("SUCCESS")
                        && nextToken.startsWith("SUCCESS")
                        && patient != null
                        && "IN_SERVICE".equals(patientStatus)
                        && update.startsWith("SUCCESS")
                        && duplicate.startsWith("ERROR")
                        && invalid.startsWith("ERROR")
                        && empty.startsWith("ERROR")
                        && missing.startsWith("ERROR")
                        && emptyId.startsWith("ERROR")
                        && invalidUpdate.startsWith("ERROR");

        System.out.println("\n===== VALIDATION =====");

        if (passed) {
            System.out.println("PASS: E1-E2 integration tests passed.");
        } else {
            System.out.println("FAIL: E1-E2 integration tests failed.");
        }
    }
}
