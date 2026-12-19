package healthdesk.e2.processing;

import java.util.Set;

/**
 * Validates parsed requests before processing.
 */
public class RequestValidator {

    private static final Set<String> SUPPORTED_COMMANDS =
            Set.of("REGISTER", "NEXT_TOKEN", "STATUS", "UPDATE", "DELETE");

    public void validate(Request request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Request cannot be null");
        }

        String command = request.getCommand();
        var parameters = request.getParameters();

        if (!SUPPORTED_COMMANDS.contains(command)) {
            throw new IllegalArgumentException(
                    "Unsupported command: " + command);
        }

        switch (command) {

            case "REGISTER":
                if (parameters.size() != 3) {
                    throw new IllegalArgumentException(
                            "REGISTER requires patient ID, name and department");
                }
                break;

            case "NEXT_TOKEN":
            case "STATUS":
                if (parameters.size() != 1) {
                    throw new IllegalArgumentException(
                            command + " requires department");
                }
                break;

            case "UPDATE":
                if (parameters.size() != 3) {
                    throw new IllegalArgumentException(
                            "UPDATE requires patient ID, field and new value");
                }
                break;

            case "DELETE":
                if (parameters.size() != 1) {
                    throw new IllegalArgumentException(
                            "DELETE requires patient ID");
                }
                break;

            default:
                throw new IllegalArgumentException(
                        "Invalid command");
        }

        for (String parameter : parameters) {
            if (parameter == null || parameter.isBlank()) {
                throw new IllegalArgumentException(
                        "Request parameters cannot be empty");
            }
        }
    }
}