
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.QueueRecord;

public class WaitingCountTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue();

        memQueue.registerPatient("P801", "Patient One", "General");
        memQueue.registerPatient("P802", "Patient Two", "General");
        memQueue.registerPatient("P803", "Patient Three", "General");

        QueueRecord queue = memQueue.getQueue("GENERAL");

        if (queue.getWaitingCount() != 3) {
            throw new AssertionError("Waiting count should initially be 3");
        }

        memQueue.advanceServingToken("General");

        if (queue.getWaitingCount() != 2) {
            throw new AssertionError("Waiting count should decrease to 2");
        }

        memQueue.advanceServingToken("General");

        if (queue.getWaitingCount() != 1) {
            throw new AssertionError("Waiting count should decrease to 1");
        }

        System.out.println("E1-T12 WAITING COUNT UPDATE TEST PASSED");
    }
}
