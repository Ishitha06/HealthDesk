
package healthdesk.e2.processing;

import java.util.List;

public class RequestValidatorTest {

    public static void main(String[] args) {

        RequestValidator validator = new RequestValidator();

        System.out.println("===== REQUEST VALIDATOR TEST =====");

        // Valid registration
        test(validator, new Request(
                "REGISTER",
                List.of("P101", "Abhishek", "CARDIOLOGY")
        ));

        // Valid next token request
        test(validator, new Request(
                "NEXT_TOKEN",
                List.of("CARDIOLOGY")
        ));

        // Valid status request
        test(validator, new Request(
                "STATUS",
                List.of("CARDIOLOGY")
        ));

        // Unsupported command
        test(validator, new Request(
                "INVALID",
                List.of("test")
        ));

        // Missing registration parameter
        test(validator, new Request(
                "REGISTER",
                List.of("P101", "Abhishek")
        ));

        // Empty patient name
        test(validator, new Request(
                "REGISTER",
                List.of("P101", "", "CARDIOLOGY")
        ));

        // Empty department
        test(validator, new Request(
                "REGISTER",
                List.of("P102", "Test Patient", "")
        ));

        System.out.println("\n===== TEST COMPLETED =====");
    }

    private static void test(
            RequestValidator validator, Request request) {

        try {
            validator.validate(request);

            System.out.println(
                    request.getCommand() + " : VALID");

        } catch (IllegalArgumentException e) {

            System.out.println(
                    request.getCommand() + " : ERROR - "
                            + e.getMessage());
        }
    }
}
