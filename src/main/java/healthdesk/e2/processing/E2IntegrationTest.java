
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;

public class E2IntegrationTest {

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-e2-test-");

        Path walPath = testDirectory.resolve("wal.log");
        Path snapshotDirectory = testDirectory.resolve("snapshots");

        MemQueue memQueue = new MemQueue(100, 3);
        ConcurrencyManager concurrencyManager = new ConcurrencyManager();

        PersistenceCoordinator persistenceCoordinator =
                new PersistenceCoordinator(walPath, snapshotDirectory);

        RequestProcessor processor = new RequestProcessor(
                concurrencyManager,
                memQueue,
                persistenceCoordinator
        );

        String[] requests = {
                "REGISTER|E2-P101|Abhishek|CARDIOLOGY",
                "NEXT_TOKEN|CARDIOLOGY",
                "STATUS|CARDIOLOGY",
                "UPDATE|E2-P101|status|COMPLETED",
                "INVALID|test",
                "REGISTER|E2-P102",
                "STATUS|"
        };

        boolean passed = true;

        for (int i = 0; i < requests.length; i++) {

            System.out.println("\nRequest " + (i + 1));
            System.out.println("Input: " + requests[i]);

            String response = processor.process(requests[i]);

            System.out.println("Output: " + response);

            if (i < 4 && !response.startsWith("SUCCESS")) {
                passed = false;
            }

            if (i >= 4 && !response.startsWith("ERROR")) {
                passed = false;
            }
        }

        System.out.println("\n===== VALIDATION =====");

        if (passed) {
            System.out.println("PASS: E2 integration tests passed.");
        } else {
            System.out.println("FAIL: One or more E2 integration tests failed.");
            System.exit(1);
        }
    }
}
