
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class RequestHandlerTest {

    public static void main(String[] args) throws Exception {

        Path testDirectory =
                Files.createTempDirectory("healthdesk-handler-test-");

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

        ExecutorService executor =
                Executors.newFixedThreadPool(3);

        try {

            String[] requests = {
                    "REGISTER|HANDLER-P101|Abhishek|CARDIOLOGY",
                    "NEXT_TOKEN|CARDIOLOGY",
                    "STATUS|CARDIOLOGY"
            };

            Future<String>[] results = new Future[3];

            for (int i = 0; i < requests.length; i++) {

                RequestHandler handler =
                        new RequestHandler(processor, requests[i]);

                results[i] = executor.submit(handler);
            }

            boolean passed = true;

            for (int i = 0; i < results.length; i++) {

                String response = results[i].get();

                System.out.println(
                        "Counter " + (i + 1) + ": " + response
                );

                if (!response.startsWith("SUCCESS")) {
                    passed = false;
                }
            }

            System.out.println("\n===== VALIDATION =====");

            if (passed) {
                System.out.println(
                        "PASS: All request handlers returned successful responses."
                );
            } else {
                System.out.println(
                        "FAIL: One or more request handlers failed."
                );
                System.exit(1);
            }

        } finally {
            executor.shutdown();
        }
    }
}
