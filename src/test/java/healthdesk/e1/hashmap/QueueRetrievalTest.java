
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.QueueRecord;

public class QueueRetrievalTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue();

        memQueue.registerPatient("P501", "Patient One", "General");
        memQueue.registerPatient("P502", "Patient Two", "General");

        QueueRecord queue = memQueue.getQueue("GENERAL");

        if (queue == null) {
            throw new AssertionError("Existing queue was not retrieved");
        }

        if (!queue.getQueueId().equals("GENERAL")) {
            throw new AssertionError("Incorrect queue ID");
        }

        if (queue.getLastIssuedToken() != 2) {
            throw new AssertionError("Expected last issued token to be 2");
        }

        if (queue.getWaitingCount() != 2) {
            throw new AssertionError("Expected waiting count to be 2");
        }

        if (memQueue.getQueue("GENERAL") != queue) {
            throw new AssertionError("Queue retrieval returned a different object");
        }

        System.out.println("E1-T09 QUEUE RETRIEVAL TEST PASSED");
    }
}
