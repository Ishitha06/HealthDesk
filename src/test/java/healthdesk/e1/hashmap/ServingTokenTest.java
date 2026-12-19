
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.QueueRecord;

public class ServingTokenTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue();

        memQueue.registerPatient("P701", "Patient One", "General");
        memQueue.registerPatient("P702", "Patient Two", "General");

        QueueRecord before = memQueue.getQueue("GENERAL");

        if (before.getServingToken() != 0) {
            throw new AssertionError("Initial serving token should be 0");
        }

        memQueue.advanceServingToken("General");

        QueueRecord after = memQueue.getQueue("GENERAL");

        if (after.getServingToken() != 1) {
            throw new AssertionError("Serving token did not advance to 1");
        }

        memQueue.advanceServingToken("General");

        if (after.getServingToken() != 2) {
            throw new AssertionError("Serving token did not advance to 2");
        }

        System.out.println("E1-T11 SERVING TOKEN ADVANCEMENT TEST PASSED");
    }
}
