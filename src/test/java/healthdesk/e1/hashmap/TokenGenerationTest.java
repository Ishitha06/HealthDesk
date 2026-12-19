
package healthdesk.e1.hashmap;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;

public class TokenGenerationTest {

    public static void main(String[] args) {

        MemQueue memQueue = new MemQueue();

        PatientRecord patient1 = memQueue.registerPatient(
                "P601", "Patient One", "General"
        );

        PatientRecord patient2 = memQueue.registerPatient(
                "P602", "Patient Two", "General"
        );

        PatientRecord patient3 = memQueue.registerPatient(
                "P603", "Patient Three", "General"
        );

        if (!patient1.getToken().equals("GENERAL-1")) {
            throw new AssertionError("First token generation failed");
        }

        if (!patient2.getToken().equals("GENERAL-2")) {
            throw new AssertionError("Second token generation failed");
        }

        if (!patient3.getToken().equals("GENERAL-3")) {
            throw new AssertionError("Third token generation failed");
        }

        if (patient1.getToken().equals(patient2.getToken())
                || patient2.getToken().equals(patient3.getToken())) {
            throw new AssertionError("Duplicate tokens generated");
        }

        System.out.println("E1-T10 TOKEN GENERATION TEST PASSED");
    }
}
