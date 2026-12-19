package healthdesk.e3.persistence;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class T17RecoveryClient {
    public static void main(String[] args) throws Exception {
        CountDownLatch done = new CountDownLatch(1);

        WebSocketClient client = new WebSocketClient(
                new URI("ws://localhost:18080")) {
            @Override
            public void onOpen(ServerHandshake handshake) {
                send("REQUEST|FINAL-STATUS|STATUS|General");
            }

            @Override
            public void onMessage(String message) {
                System.out.println(message);
                if (message.startsWith("RESPONSE|FINAL-STATUS|")) {
                    done.countDown();
                }
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {}

            @Override
            public void onError(Exception error) {
                System.out.println("ERROR: " + error.getMessage());
            }
        };

        try {
            if (!client.connectBlocking(5, TimeUnit.SECONDS))
                throw new IllegalStateException("Connection failed");
            if (!done.await(5, TimeUnit.SECONDS))
                throw new IllegalStateException("No status response");
        } finally {
            client.close();
        }
    }
}
