
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

public class CounterAssignmentTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue(100, 2);

        PatientRecord p1 = memQueue.registerPatient(
                "P1301", "Patient One", "General"
        );

        PatientRecord p2 = memQueue.registerPatient(
                "P1302", "Patient Two", "General"
        );

        PatientRecord p3 = memQueue.registerPatient(
                "P1303", "Patient Three", "General"
        );

        PatientRecord p4 = memQueue.registerPatient(
                "P1304", "Patient Four", "General"
        );

        if (!p1.getAssignedCounter().equals("COUNTER-1")) {
            throw new AssertionError("P1 should be assigned COUNTER-1");
        }

        if (!p2.getAssignedCounter().equals("COUNTER-2")) {
            throw new AssertionError("P2 should be assigned COUNTER-2");
        }

        if (!p3.getAssignedCounter().equals("COUNTER-1")) {
            throw new AssertionError("P3 should be assigned COUNTER-1");
        }

        if (!p4.getAssignedCounter().equals("COUNTER-2")) {
            throw new AssertionError("P4 should be assigned COUNTER-2");
        }

        PatientRecord otherDepartment = memQueue.registerPatient(
                "P1305", "Patient Five", "Dental"
        );

        if (!otherDepartment.getAssignedCounter().equals("COUNTER-1")) {
            throw new AssertionError(
                    "Counter assignment should restart independently for Dental"
            );
        }

        System.out.println("E1-T18 COUNTER ASSIGNMENT TEST PASSED");
    }
}
