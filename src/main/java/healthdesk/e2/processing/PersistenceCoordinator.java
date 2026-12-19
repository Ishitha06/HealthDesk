
package healthdesk.e2.processing;

import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;
import healthdesk.e3.persistence.LSNManager;
import healthdesk.e3.persistence.RecoveryManager;
import healthdesk.e3.persistence.RecoveryResult;
import healthdesk.e3.persistence.SnapshotData;
import healthdesk.e3.persistence.SnapshotManager;
import healthdesk.e3.persistence.WALManager;
import healthdesk.e3.persistence.WALRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Coordinates durable HealthDesk state between E2 and E3.
 *
 * Stores the complete logical state in one WAL record.
 * Supports patients, queues and counter-assignment indexes.
 */
public class PersistenceCoordinator {

    private static final String STATE_KEY = "HEALTHDESK_STATE_V1";

    private final LSNManager lsnManager;
    private final WALManager walManager;
    private final SnapshotManager snapshotManager;
    private final Path snapshotDirectory;

    public PersistenceCoordinator() {
        this(
                Paths.get("data", "wal.log"),
                Paths.get("data", "snapshots")
        );
    }

    public PersistenceCoordinator(
            Path walPath,
            Path snapshotDirectory) {

        if (walPath == null || snapshotDirectory == null) {
            throw new IllegalArgumentException(
                    "Persistence paths cannot be null"
            );
        }

        this.snapshotDirectory = snapshotDirectory;

        this.lsnManager = new LSNManager();
        this.walManager = new WALManager(lsnManager, walPath);
        this.snapshotManager = new SnapshotManager(snapshotDirectory);
    }

    /**
     * Persists a complete candidate state.
     * Returns only after WAL force succeeds.
     */
    public synchronized long persistState(
            Map<String, PatientRecord> patients,
            Map<String, QueueRecord> queues,
            Map<String, Integer> counterIndexes)
            throws IOException {

        String serialized = serializeState(
                patients, queues, counterIndexes
        );

        return walManager.append(
                WALRecord.Operation.PUT,
                STATE_KEY,
                serialized
        );
    }

    /**
     * Backward-compatible overload.
     */
    public synchronized long persistState(
            Map<String, PatientRecord> patients,
            Map<String, QueueRecord> queues)
            throws IOException {

        return persistState(
                patients,
                queues,
                new LinkedHashMap<>()
        );
    }

    /**
     * Creates a snapshot of the complete logical state.
     * E2 must hold its write lock while calling this method.
     */
    public synchronized Path createSnapshot(
            Map<String, PatientRecord> patients,
            Map<String, QueueRecord> queues,
            Map<String, Integer> counterIndexes)
            throws IOException {

        String serialized = serializeState(
                patients, queues, counterIndexes
        );

        Map<String, String> snapshotState = new LinkedHashMap<>();
        snapshotState.put(STATE_KEY, serialized);

        long snapshotLSN = lsnManager.getCurrentLSN();

        return snapshotManager.saveSnapshot(
                snapshotLSN,
                snapshotState
        );
    }

    /**
     * Backward-compatible overload.
     */
    public synchronized Path createSnapshot(
            Map<String, PatientRecord> patients,
            Map<String, QueueRecord> queues)
            throws IOException {

        return createSnapshot(
                patients,
                queues,
                new LinkedHashMap<>()
        );
    }

    /**
     * Loads the latest valid snapshot and replays newer WAL records.
     */
    public synchronized RecoveredState recover() throws IOException {

        Path latestSnapshot = findLatestValidSnapshot();

        if (latestSnapshot == null) {
            latestSnapshot = snapshotDirectory.resolve(
                    "snapshot-0.snap"
            );
        }

        RecoveryManager recoveryManager = new RecoveryManager(
                snapshotManager,
                walManager,
                lsnManager,
                latestSnapshot
        );

        RecoveryResult result = recoveryManager.recover();

        String serialized = result.getRecoveredState().get(STATE_KEY);

        if (serialized == null) {
            return new RecoveredState(
                    new LinkedHashMap<>(),
                    new LinkedHashMap<>(),
                    new LinkedHashMap<>(),
                    result.getRecoveredLSN()
            );
        }

        RecoveredState decoded = deserializeState(serialized);

        return new RecoveredState(
                decoded.getPatients(),
                decoded.getQueues(),
                decoded.getCounterIndexes(),
                result.getRecoveredLSN()
        );
    }

    /**
     * Selects the newest snapshot whose outer and inner state
     * formats can both be read.
     */
    private Path findLatestValidSnapshot() throws IOException {

        if (!Files.isDirectory(snapshotDirectory)) {
            return null;
        }

        Pattern pattern = Pattern.compile(
                "snapshot-(\\d+)\\.snap"
        );

        List<Path> candidates = new ArrayList<>();

        try (var files = Files.list(snapshotDirectory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> pattern.matcher(
                            path.getFileName().toString()
                    ).matches())
                    .forEach(candidates::add);
        }

        candidates.sort(Comparator.comparingLong(
                PersistenceCoordinator::getSnapshotLSN
        ).reversed());

        for (Path candidate : candidates) {
            try {
                SnapshotData data =
                        snapshotManager.loadSnapshot(candidate);

                String serialized =
                        data.getState().get(STATE_KEY);

                if (serialized != null) {
                    deserializeState(serialized);
                }

                return candidate;

            } catch (IOException | RuntimeException ignored) {
                // Try the next older snapshot.
            }
        }

        return null;
    }

    private static long getSnapshotLSN(Path path) {

        String filename = path.getFileName().toString();

        java.util.regex.Matcher matcher = Pattern.compile(
                "snapshot-(\\d+)\\.snap"
        ).matcher(filename);

        if (!matcher.matches()) {
            return -1;
        }

        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * V2 format:
     *
     * HEALTHDESK_STATE_V2
     * P|patient fields...
     * Q|queue fields...
     * C|department|next counter index
     */
    private String serializeState(
            Map<String, PatientRecord> patients,
            Map<String, QueueRecord> queues,
            Map<String, Integer> counterIndexes) {

        if (patients == null || queues == null
                || counterIndexes == null) {
            throw new IllegalArgumentException(
                    "State collections cannot be null"
            );
        }

        StringBuilder output = new StringBuilder();

        output.append("HEALTHDESK_STATE_V2\n");

        for (PatientRecord patient : patients.values()) {

            if (patient == null) {
                throw new IllegalArgumentException(
                        "Patient collection contains null"
                );
            }

            output.append("P|")
                    .append(encode(patient.getPatientID())).append("|")
                    .append(encode(patient.getName())).append("|")
                    .append(encode(patient.getToken())).append("|")
                    .append(encode(patient.getDepartment())).append("|")
                    .append(encode(patient.getStatus())).append("|")
                    .append(encode(patient.getAssignedCounter())).append("|")
                    .append(encode(patient.getArrivalTime().toString()))
                    .append("\n");
        }

        for (QueueRecord queue : queues.values()) {

            if (queue == null) {
                throw new IllegalArgumentException(
                        "Queue collection contains null"
                );
            }

            output.append("Q|")
                    .append(encode(queue.getQueueId())).append("|")
                    .append(encode(queue.getDepartment())).append("|")
                    .append(queue.getServingToken()).append("|")
                    .append(queue.getLastIssuedToken()).append("|")
                    .append(queue.getWaitingCount()).append("|")
                    .append(queue.getActiveCounters())
                    .append("\n");
        }

        for (Map.Entry<String, Integer> entry
                : counterIndexes.entrySet()) {

            if (entry.getKey() == null
                    || entry.getValue() == null
                    || entry.getValue() < 0) {
                throw new IllegalArgumentException(
                        "Invalid counter index entry"
                );
            }

            output.append("C|")
                    .append(encode(entry.getKey())).append("|")
                    .append(entry.getValue())
                    .append("\n");
        }

        return output.toString();
    }

    /**
     * Reads both V1 and V2 state formats.
     * V1 states recover with empty counter indexes.
     */
    private RecoveredState deserializeState(String serialized)
            throws IOException {

        Map<String, PatientRecord> patients = new LinkedHashMap<>();
        Map<String, QueueRecord> queues = new LinkedHashMap<>();
        Map<String, Integer> counterIndexes = new LinkedHashMap<>();

        if (serialized == null) {
            throw new IOException("Recovered state cannot be null");
        }

        String[] lines = serialized.split("\n");

        if (lines.length == 0
                || (!lines[0].equals("HEALTHDESK_STATE_V1")
                && !lines[0].equals("HEALTHDESK_STATE_V2"))) {
            throw new IOException(
                    "Invalid HealthDesk state format"
            );
        }

        boolean versionTwo =
                lines[0].equals("HEALTHDESK_STATE_V2");

        try {
            for (int i = 1; i < lines.length; i++) {

                if (lines[i].isBlank()) {
                    continue;
                }

                String[] parts = lines[i].split("\\|", -1);

                switch (parts[0]) {

                    case "P": {
                        if (parts.length != 8) {
                            throw new IOException(
                                    "Invalid patient record"
                            );
                        }

                        String patientId = decode(parts[1]);

                        PatientRecord patient = new PatientRecord(
                                patientId,
                                decode(parts[2]),
                                decode(parts[3]),
                                decode(parts[4]),
                                decode(parts[5]),
                                decode(parts[6]),
                                LocalDateTime.parse(decode(parts[7]))
                        );

                        if (patients.putIfAbsent(
                                patientId, patient) != null) {
                            throw new IOException(
                                    "Duplicate patient ID: " + patientId
                            );
                        }
                        break;
                    }

                    case "Q": {
                        if (parts.length != 7) {
                            throw new IOException(
                                    "Invalid queue record"
                            );
                        }

                        String queueId = decode(parts[1]);

                        QueueRecord queue = new QueueRecord(
                                queueId,
                                decode(parts[2]),
                                Integer.parseInt(parts[3]),
                                Integer.parseInt(parts[4]),
                                Integer.parseInt(parts[5]),
                                Integer.parseInt(parts[6])
                        );

                        if (queues.putIfAbsent(
                                queueId, queue) != null) {
                            throw new IOException(
                                    "Duplicate queue ID: " + queueId
                            );
                        }
                        break;
                    }

                    case "C": {
                        if (!versionTwo || parts.length != 3) {
                            throw new IOException(
                                    "Invalid counter index record"
                            );
                        }

                        String department = decode(parts[1]);
                        int index = Integer.parseInt(parts[2]);

                        if (index < 0
                                || counterIndexes.putIfAbsent(
                                department, index) != null) {
                            throw new IOException(
                                    "Invalid or duplicate counter index"
                            );
                        }
                        break;
                    }

                    default:
                        throw new IOException(
                                "Unknown recovered record type: "
                                        + parts[0]
                        );
                }
            }

        } catch (RuntimeException e) {
            throw new IOException(
                    "Invalid data in recovered HealthDesk state",
                    e
            );
        }

        return new RecoveredState(
                patients,
                queues,
                counterIndexes,
                0
        );
    }

    private String encode(String value) {

        if (value == null) {
            throw new IllegalArgumentException(
                    "Cannot encode null"
            );
        }

        return Base64.getEncoder().encodeToString(
                value.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String decode(String value) {

        return new String(
                Base64.getDecoder().decode(value),
                StandardCharsets.UTF_8
        );
    }

    /**
     * Complete recovered logical state.
     */
    public static class RecoveredState {

        private final Map<String, PatientRecord> patients;
        private final Map<String, QueueRecord> queues;
        private final Map<String, Integer> counterIndexes;
        private final long recoveredLSN;

        public RecoveredState(
                Map<String, PatientRecord> patients,
                Map<String, QueueRecord> queues,
                Map<String, Integer> counterIndexes,
                long recoveredLSN) {

            this.patients = patients;
            this.queues = queues;
            this.counterIndexes = counterIndexes;
            this.recoveredLSN = recoveredLSN;
        }

        public Map<String, PatientRecord> getPatients() {
            return patients;
        }

        public Map<String, QueueRecord> getQueues() {
            return queues;
        }

        public Map<String, Integer> getCounterIndexes() {
            return counterIndexes;
        }

        public long getRecoveredLSN() {
            return recoveredLSN;
        }
    }
}
