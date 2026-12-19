
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;

public class RequestProcessorTest {

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-processor-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory = testDirectory.resolve("snapshots");

        MemQueue memQueue = new MemQueue();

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

        System.out.println("===== REQUEST PROCESSOR TEST =====");

        System.out.println("\nTest 1: Valid registration");
        String registration = processor.process(
                "REGISTER|P101|Abhishek|CARDIOLOGY"
        );
        System.out.println(registration);

        System.out.println("\nTest 2: Valid status request");
        String status = processor.process(
                "STATUS|CARDIOLOGY"
        );
        System.out.println(status);

        System.out.println("\nTest 3: Invalid command");
        String invalid = processor.process(
                "INVALID|test"
        );
        System.out.println(invalid);

        System.out.println("\nTest 4: Missing parameters");
        String missing = processor.process(
                "REGISTER|P102"
        );
        System.out.println(missing);

        boolean passed =
                registration.startsWith("SUCCESS")
                        && status.startsWith("SUCCESS")
                        && invalid.startsWith("ERROR")
                        && missing.startsWith("ERROR");

        System.out.println("\n===== VALIDATION =====");

        if (passed) {
            System.out.println("PASS: All request processor tests passed.");
        } else {
            System.out.println("FAIL: Request processor tests failed.");
        }
    }
}
