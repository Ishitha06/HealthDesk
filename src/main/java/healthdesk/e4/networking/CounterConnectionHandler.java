
package healthdesk.e4.networking;

import healthdesk.e2.processing.RequestProcessor;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles WebSocket communication between HealthDesk counter clients
 * and the backend processing engine.
 *
 * Responsibilities:
 * - Assign unique counter IDs to connected clients.
 * - Enforce the maximum number of active counter connections.
 * - Receive and parse incoming protocol messages.
 * - Forward valid application requests to Engine 2 (E2).
 * - Convert E2 processing results into network responses.
 * - Send responses to the originating counter client.
 * - Release counter slots when clients disconnect.
 *
 * E4 handles network communication, while E2 handles
 * application request validation, concurrency and processing.
 */
public class CounterConnectionHandler extends HealthDeskWebSocketServer {

    private final CounterManager counterManager;

    /*
     * Maps each active WebSocket connection to its assigned counter ID.
     *
     * ConcurrentHashMap allows safe access when multiple counter
     * connections are active simultaneously.
     */
    private final Map<WebSocket, Integer> connectedCounters;

    /*
     * Shared E2 request processor.
     *
     * A single instance is maintained so all counter clients use
     * the same E2 processing engine and shared E1 in-memory state.
     */
    private final RequestProcessor requestProcessor;

    /**
     * Initializes the counter connection handler.
     *
     * @param port WebSocket server port
     */
    public CounterConnectionHandler(int port) {
        super(port);

        counterManager = new CounterManager();
        connectedCounters = new ConcurrentHashMap<>();

        // Initialize the integrated E2 request processing engine.
        requestProcessor = new RequestProcessor();
    }

    /**
     * Called when a counter client establishes a WebSocket connection.
     *
     * Assigns an available counter ID to the connected client.
     * If all counter slots are occupied, the connection is rejected.
     *
     * @param connection established WebSocket connection
     * @param handshake client handshake information
     */
    @Override
    public void onOpen(WebSocket connection, ClientHandshake handshake) {

        // Request an available counter slot from CounterManager.
        int counterId = counterManager.assignCounter();

        // Reject the connection if the maximum counter capacity is reached.
        if (counterId == -1) {

            connection.send("ERROR|Maximum 3 counters allowed");

            connection.close(1008, "Counter capacity reached");

            System.out.println(
                    "Connection rejected: maximum counter capacity reached."
            );

            return;
        }

        // Associate the WebSocket connection with its assigned counter ID.
        connectedCounters.put(connection, counterId);

        System.out.println(
                "Counter " + counterId + " connected: "
                        + connection.getRemoteSocketAddress()
        );

        // Inform the client that its connection was successful.
        connection.send("CONNECTED|" + counterId);
    }

    /**
     * Handles messages received from connected counter clients.
     *
     * Processing sequence:
     * 1. Identify the connected counter.
     * 2. Parse the incoming E4 protocol message.
     * 3. Convert the message into E2's raw request format.
     * 4. Forward the request to E2 RequestProcessor.
     * 5. Convert the E2 result into an E4 protocol response.
     * 6. Return the response to the originating counter.
     *
     * @param connection client WebSocket connection
     * @param message received protocol message
     */
    @Override
    public void onMessage(WebSocket connection, String message) {

        // Identify the counter associated with this connection.
        Integer counterId = connectedCounters.get(connection);

        // Reject messages from connections that are not registered.
        if (counterId == null) {

            connection.send("ERROR|COUNTER_NOT_REGISTERED");

            return;
        }

        System.out.println(
                "Counter " + counterId + " sent: " + message
        );

        try {

            /*
             * STEP 1: Parse the E4 network protocol.
             *
             * Expected format:
             * REQUEST|requestId|operation|payload
             *
             * ProtocolMessage extracts the request ID,
             * operation and remaining payload.
             */
            ProtocolMessage request = ProtocolMessage.parse(message);

            /*
             * STEP 2: Convert the E4 message into E2's raw format.
             *
             * E4 format:
             * REQUEST|REQ001|REGISTER|P101|Abhishek|General
             *
             * E2 format:
             * REGISTER|P101|Abhishek|General
             *
             * E4 removes its network envelope before forwarding
             * the application request to E2.
             */
            String rawE2Request =
                    request.getOperation() + "|" + request.getPayload();

            /*
             * STEP 3: Forward the request to E2.
             *
             * E2 performs:
             * - Application request parsing.
             * - Request validation.
             * - Concurrency control.
             * - Execution of the requested operation through E1.
             *
             * E4 does not duplicate these responsibilities.
             */
            String e2Result = requestProcessor.process(rawE2Request);

            /*
             * STEP 4: Interpret the E2 processing result.
             *
             * E2 response formats:
             * SUCCESS|message
             * ERROR|message
             *
             * The split limit of 2 preserves any additional
             * pipe characters inside the response message.
             */
            String[] resultParts = e2Result.split("\\|", 2);

            String status = resultParts[0];

            String payload = resultParts.length > 1
                    ? resultParts[1]
                    : "EMPTY_RESPONSE";

            /*
             * STEP 5: Build the E4 network response.
             *
             * The original request ID is retained so the
             * client can identify which request was completed.
             */
            ProtocolResponse response;

            if ("SUCCESS".equals(status)) {

                response = ProtocolResponse.success(
                        request.getRequestId(),
                        payload
                );

            } else if ("ERROR".equals(status)) {

                response = ProtocolResponse.error(
                        request.getRequestId(),
                        payload
                );

            } else {

                response = ProtocolResponse.error(
                        request.getRequestId(),
                        "INVALID_E2_RESPONSE"
                );
            }

            /*
             * STEP 6: Return the response through the same
             * WebSocket connection that submitted the request.
             */
            connection.send(response.toMessage());

            System.out.println(
                    "Request " + request.getRequestId()
                            + " processed for Counter " + counterId
                            + " with status: " + status
            );

        } catch (IllegalArgumentException exception) {

            /*
             * Handles malformed E4 protocol messages.
             *
             * Application validation errors from E2 are normally
             * returned as ERROR strings by RequestProcessor.
             */
            ProtocolResponse response = ProtocolResponse.error(
                    "UNKNOWN",
                    "MALFORMED_REQUEST"
            );

            connection.send(response.toMessage());

            System.out.println(
                    "Malformed request rejected from Counter " + counterId
            );

        } catch (Exception exception) {

            /*
             * Handles unexpected integration or processing errors.
             * Prevents an individual request failure from terminating
             * the entire HealthDesk server.
             */
            ProtocolResponse response = ProtocolResponse.error(
                    "UNKNOWN",
                    "INTERNAL_ERROR"
            );

            connection.send(response.toMessage());

            System.err.println(
                    "E4-E2 integration error: " + exception.getMessage()
            );
        }
    }

    /**
     * Releases the assigned counter slot when a client disconnects.
     *
     * @param connection closed WebSocket connection
     * @param code closing status code
     * @param reason closing reason
     * @param remote whether the remote client initiated the closure
     */
    @Override
    public void onClose(
            WebSocket connection,
            int code,
            String reason,
            boolean remote
    ) {

        // Remove the connection and retrieve its assigned counter ID.
        Integer counterId = connectedCounters.remove(connection);

        if (counterId != null) {

            // Make the counter slot available for another client.
            counterManager.releaseCounter(counterId);

            System.out.println(
                    "Counter " + counterId + " disconnected."
            );
        }
    }

    /**
     * Handles networking errors associated with WebSocket connections.
     *
     * @param connection connection associated with the error, if available
     * @param exception encountered networking exception
     */
    @Override
    public void onError(WebSocket connection, Exception exception) {

        System.err.println(
                "E4 networking error: " + exception.getMessage()
        );
    }
}
