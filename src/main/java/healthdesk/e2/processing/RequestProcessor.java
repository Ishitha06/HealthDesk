
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;

/**
 * Coordinates request parsing, validation,
 * concurrency control and E1 operations.
 */
public class RequestProcessor {

    private final RequestParser parser;
    private final RequestValidator validator;
    private final ConcurrencyManager concurrencyManager;
    private final ResponseBuilder responseBuilder;
    private final MemQueue memQueue;

    // Default constructor
    public RequestProcessor() {
        this(new ConcurrencyManager(), new MemQueue());
    }

    // Existing constructor retained for compatibility
    public RequestProcessor(ConcurrencyManager concurrencyManager) {
        this(concurrencyManager, new MemQueue());
    }

    // Constructor for shared E1 and E2 integration
    public RequestProcessor(
            ConcurrencyManager concurrencyManager,
            MemQueue memQueue) {

        if (concurrencyManager == null || memQueue == null) {
            throw new IllegalArgumentException(
                    "ConcurrencyManager and MemQueue cannot be null"
            );
        }

        this.parser = new RequestParser();
        this.validator = new RequestValidator();
        this.concurrencyManager = concurrencyManager;
        this.responseBuilder = new ResponseBuilder();
        this.memQueue = memQueue;
    }

    /**
     * Processes an incoming request.
     */
    public String process(String rawRequest) {

        try {
            Request request = parser.parse(rawRequest);

            validator.validate(request);

            String command = request.getCommand();

            switch (command) {

                case "REGISTER":
                    return executeWrite(request);

                case "NEXT_TOKEN":
                    return executeWrite(request);

                case "UPDATE":
                    return executeWrite(request);

                case "STATUS":
                    return executeRead(request);

                default:
                    return responseBuilder.error(
                            "Unsupported command: " + command
                    );
            }

        } catch (IllegalArgumentException | IllegalStateException e) {

            return responseBuilder.error(e.getMessage());
        }
    }

    /**
     * Executes operations that modify shared state.
     */
    private String executeWrite(Request request) {

        concurrencyManager.acquireWriteLock();

        try {
            switch (request.getCommand()) {

                case "REGISTER": {
                    PatientRecord patient =
                            memQueue.registerPatient(
                                    request.getParameters().get(0),
                                    request.getParameters().get(1),
                                    request.getParameters().get(2)
                            );

                    return responseBuilder.success(
                            "Patient registered"
                                    + "|Patient ID: " + patient.getPatientID()
                                    + "|Token: " + patient.getToken()
                                    + "|Counter: " + patient.getAssignedCounter()
                    );
                }

                case "NEXT_TOKEN": {
                    QueueRecord queue =
                            memQueue.advanceServingToken(
                                    request.getParameters().get(0)
                            );

                    return responseBuilder.success(
                            "Serving token advanced"
                                    + "|Department: " + queue.getDepartment()
                                    + "|Serving token: " + queue.getServingToken()
                    );
                }

                case "UPDATE": {
                    memQueue.updatePatient(
                            request.getParameters().get(0),
                            request.getParameters().get(1),
                            request.getParameters().get(2)
                    );

                    return responseBuilder.success(
                            "Patient updated: "
                                    + request.getParameters().get(0)
                    );
                }

                default:
                    return responseBuilder.error(
                            "Invalid write operation"
                    );
            }

        } finally {
            concurrencyManager.releaseWriteLock();
        }
    }

    /**
     * Executes read-only operations.
     */
    private String executeRead(Request request) {

        concurrencyManager.acquireReadLock();

        try {
            if ("STATUS".equals(request.getCommand())) {

                String department =
                        request.getParameters().get(0);

                QueueRecord queue = memQueue.getQueue(department);

                if (queue == null) {
                    return responseBuilder.error(
                            "Queue not found: " + department
                    );
                }

                return responseBuilder.success(
                        "Department: " + queue.getDepartment()
                                + "|Serving token: " + queue.getServingToken()
                                + "|Last issued token: " + queue.getLastIssuedToken()
                                + "|Waiting count: " + queue.getWaitingCount()
                                + "|Active counters: " + queue.getActiveCounters()
                );
            }

            return responseBuilder.error("Invalid read operation");

        } finally {
            concurrencyManager.releaseReadLock();
        }
    }

    public ConcurrencyManager getConcurrencyManager() {
        return concurrencyManager;
    }
}
