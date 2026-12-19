
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;

public class QueueInsertionTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue();

        PatientRecord patient = memQueue.registerPatient(
                "P401",
                "Test Patient",
                "General"
        );

        QueueRecord queue = memQueue.getQueue("GENERAL");

        if (queue == null) {
            throw new AssertionError("Queue record was not created");
        }

        if (!queue.getQueueId().equals("GENERAL")) {
            throw new AssertionError("Incorrect queue ID");
        }

        if (!queue.getDepartment().equals("General")) {
            throw new AssertionError("Incorrect department");
        }

        if (queue.getLastIssuedToken() != 1) {
            throw new AssertionError("Last issued token should be 1");
        }

        if (queue.getWaitingCount() != 1) {
            throw new AssertionError("Waiting count should be 1");
        }

        if (!patient.getPatientID().equals("P401")) {
            throw new AssertionError("Patient registration failed");
        }

        System.out.println("E1-T08 QUEUE INSERTION TEST PASSED");
    }
}
