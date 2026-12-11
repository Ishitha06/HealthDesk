
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;

public class E1E2IntegrationTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(100, 3);

        ConcurrencyManager concurrencyManager =
                new ConcurrencyManager();

        RequestProcessor processor =
                new RequestProcessor(concurrencyManager, memQueue);

        System.out.println("===== E1-E2 INTEGRATION TEST =====");

        // Test 1: Register patient
        System.out.println("\nTEST 1: Patient Registration");

        System.out.println(
                processor.process("REGISTER|P101|Ananya|General")
        );

        // Test 2: Register another patient
        System.out.println("\nTEST 2: Second Patient Registration");

        System.out.println(
                processor.process("REGISTER|P102|Ishitha|General")
        );

        // Test 3: Retrieve queue status
        System.out.println("\nTEST 3: Queue Status");

        System.out.println(
                processor.process("STATUS|General")
        );

        // Test 4: Advance serving token
        System.out.println("\nTEST 4: Advance Serving Token");

        System.out.println(
                processor.process("NEXT_TOKEN|General")
        );
        System.out.println(
                "P101 Status: " + memQueue.getPatient("P101").getStatus()
        );

        // Test 5: Update patient
        System.out.println("\nTEST 5: Update Patient");

        System.out.println(
                processor.process("UPDATE|P101|STATUS|COMPLETED")
        );

        // Test 6: Duplicate registration
        System.out.println("\nTEST 6: Duplicate Registration");

        System.out.println(
                processor.process("REGISTER|P101|Ananya|General")
        );

        // Test 7: Invalid request
        System.out.println("\nTEST 7: Invalid Request");

        System.out.println(
                processor.process("INVALID|P103")
        );

        System.out.println("\n===== TEST COMPLETED =====");
        System.out.println("\nTEST 8: Empty Request");
        System.out.println(processor.process(""));

        System.out.println("\nTEST 9: Missing Parameters");
        System.out.println(processor.process("REGISTER|P103"));

        System.out.println("\nTEST 10: Empty Patient ID");
        System.out.println(processor.process("REGISTER||Ananya|General"));

        System.out.println("\nTEST 11: Invalid Update");
        System.out.println(processor.process("UPDATE|P101|AGE|20"));
    }
}
