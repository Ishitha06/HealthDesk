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
 */
public class CounterConnectionHandler extends HealthDeskWebSocketServer {

    private final CounterManager counterManager;

    /**
     * Maps each active WebSocket connection to its assigned counter ID.
     */
    private final Map<WebSocket, Integer> connectedCounters;

    /**
     * Shared E2 request processor.
     */
    private final RequestProcessor requestProcessor;

    /**
     * Initializes the handler with the default E2 request processor.
     *
     * @param port WebSocket server port
     */
    public CounterConnectionHandler(int port) {
        this(port, new RequestProcessor());
    }

    /**
     * Initializes the handler with an injected E2 request processor.
     *
     * This constructor supports isolated persistence configuration
     * during integration testing.
     *
     * @param port WebSocket server port
     * @param requestProcessor shared E2 request processor
     */
    public CounterConnectionHandler(
            int port,
            RequestProcessor requestProcessor
    ) {
        super(port);

        if (requestProcessor == null) {
            throw new IllegalArgumentException(
                    "RequestProcessor cannot be null"
            );
        }

        counterManager = new CounterManager();
        connectedCounters = new ConcurrentHashMap<>();
        this.requestProcessor = requestProcessor;
    }

    /**
     * Called when a counter client establishes a WebSocket connection.
     *
     * Assigns an available counter ID to the connected client.
     */
    @Override
    public void onOpen(WebSocket connection, ClientHandshake handshake) {

        int counterId = counterManager.assignCounter();

        if (counterId == -1) {

            connection.send("ERROR|Maximum 3 counters allowed");

            connection.close(1008, "Counter capacity reached");

            System.out.println(
                    "Connection rejected: maximum counter capacity reached."
            );

            return;
        }

        connectedCounters.put(connection, counterId);

        System.out.println(
                "Counter " + counterId + " connected: "
                        + connection.getRemoteSocketAddress()
        );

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
     */
    @Override
    public void onMessage(WebSocket connection, String message) {

        Integer counterId = connectedCounters.get(connection);

        if (counterId == null) {

            connection.send("ERROR|COUNTER_NOT_REGISTERED");

            return;
        }

        System.out.println(
                "Counter " + counterId + " sent: " + message
        );

        try {

            // Parse the E4 network protocol.
            ProtocolMessage request = ProtocolMessage.parse(message);

            // Convert E4 format into E2 request format.
            String rawE2Request =
                    request.getOperation() + "|" + request.getPayload();

            // Forward the request to E2.
            String e2Result = requestProcessor.process(rawE2Request);

            // Interpret the E2 processing result.
            String[] resultParts = e2Result.split("\\|", 2);

            String status = resultParts[0];

            String payload = resultParts.length > 1
                    ? resultParts[1]
                    : "EMPTY_RESPONSE";

            // Build the E4 network response.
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

            // Return the response to the originating client.
            connection.send(response.toMessage());

            System.out.println(
                    "Request " + request.getRequestId()
                            + " processed for Counter " + counterId
                            + " with status: " + status
            );

        } catch (IllegalArgumentException exception) {

            ProtocolResponse response = ProtocolResponse.error(
                    "UNKNOWN",
                    "MALFORMED_REQUEST"
            );

            connection.send(response.toMessage());

            System.out.println(
                    "Malformed request rejected from Counter " + counterId
            );

        } catch (Exception exception) {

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
     */
    @Override
    public void onClose(
            WebSocket connection,
            int code,
            String reason,
            boolean remote
    ) {

        Integer counterId = connectedCounters.remove(connection);

        if (counterId != null) {

            counterManager.releaseCounter(counterId);

            System.out.println(
                    "Counter " + counterId + " disconnected."
            );
        }
    }

    /**
     * Handles networking errors associated with WebSocket connections.
     */
    @Override
    public void onError(WebSocket connection, Exception exception) {

        System.err.println(
                "E4 networking error: " + exception.getMessage()
        );
    }
}