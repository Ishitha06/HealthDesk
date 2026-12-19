package healthdesk.e3.persistence;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class MalformedRequestTestClient {

    private static final String[] MALFORMED = {
        "HELLO",
        "REQUEST",
        "REQUEST||STATUS|General",
        "REQUEST|ID1",
        "REQUEST|ID2|",
        "REQUEST|ID3|STATUS",
        "BAD|ID4|STATUS|General",
        "REQUEST|ID5||General",
        "REQUEST|||",
        "INVALID_MESSAGE"
    };

    public static void main(String[] args) throws Exception {

        CountDownLatch completed = new CountDownLatch(1);
        AtomicInteger rejected = new AtomicInteger(0);
        AtomicInteger connected = new AtomicInteger(0);

        WebSocketClient client = new WebSocketClient(
                new URI("ws://localhost:18080")) {

            @Override
            public void onOpen(ServerHandshake handshake) {
                System.out.println("CONNECTED TO HEALTHDESK");
            }

            @Override
            public void onMessage(String message) {

                System.out.println("SERVER: " + message);

                if (message.startsWith("CONNECTED|")) {
                    if (connected.getAndIncrement() == 0) {
                        send(MALFORMED[0]);
                    }
                    return;
                }

                if (message.contains("MALFORMED_REQUEST")) {

                    int count = rejected.incrementAndGet();

                    if (count < MALFORMED.length) {
                        send(MALFORMED[count]);
                    } else {
                        send("REQUEST|MALFORMED-CHECK|STATUS|General");
                    }

                } else if (message.startsWith(
                        "RESPONSE|MALFORMED-CHECK|SUCCESS")) {

                    completed.countDown();

                } else if (message.startsWith(
                        "RESPONSE|MALFORMED-CHECK|ERROR")) {

                    System.out.println("VALID REQUEST FAILED");
                    completed.countDown();
                }
            }

            @Override
            public void onClose(
                    int code, String reason, boolean remote) {
                System.out.println("CONNECTION CLOSED");
            }

            @Override
            public void onError(Exception error) {
                System.out.println("ERROR: " + error.getMessage());
            }
        };

        try {
            if (!client.connectBlocking(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Connection failed");
            }

            if (!completed.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test timed out");
            }

            System.out.println("Malformed requests rejected: "
                    + rejected.get());

            if (rejected.get() == 10) {
                System.out.println(
                        "E4 MALFORMED REQUEST TEST: 10/10 REJECTED");
            } else {
                throw new IllegalStateException(
                        "Expected 10 rejected requests");
            }

        } finally {
            client.close();
        }
    }
}
