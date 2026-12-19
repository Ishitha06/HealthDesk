
package healthdesk.e2.processing;

import healthdesk.e1.MemQueue;
import healthdesk.e1.model.PatientRecord;
import healthdesk.e1.model.QueueRecord;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Coordinates E2 request processing, E1 memory operations
 * and E3 durable persistence.
 *
 * E2 maintains the complete logical state independently
 * of E1's bounded LRU cache.
 */
public class RequestProcessor {

    private final RequestParser parser;
    private final RequestValidator validator;
    private final ConcurrencyManager concurrencyManager;
    private final ResponseBuilder responseBuilder;
    private final MemQueue memQueue;
    private final PersistenceCoordinator persistenceCoordinator;

    private final Map<String, PatientRecord> patients =
            new LinkedHashMap<>();

    private final Map<String, QueueRecord> queues =
            new LinkedHashMap<>();

    private final Map<String, Integer> counterIndexes =
            new LinkedHashMap<>();

    private volatile boolean recoveryRequired = false;

    public RequestProcessor() {
        this(new ConcurrencyManager(), new MemQueue());
    }

    // Retained for E4 compatibility.
    public RequestProcessor(ConcurrencyManager concurrencyManager) {
        this(concurrencyManager, new MemQueue());
    }

    // Retained for existing E1-E2 integration.
    public RequestProcessor(
            ConcurrencyManager concurrencyManager,
            MemQueue memQueue) {

        this(
                concurrencyManager,
                memQueue,
                new PersistenceCoordinator()
        );
    }

    // Injectable persistence coordinator for testing.
    public RequestProcessor(
            ConcurrencyManager concurrencyManager,
            MemQueue memQueue,
            PersistenceCoordinator persistenceCoordinator) {

        if (concurrencyManager == null
                || memQueue == null
                || persistenceCoordinator == null) {
            throw new IllegalArgumentException(
                    "RequestProcessor dependencies cannot be null"
            );
        }

        this.parser = new RequestParser();
        this.validator = new RequestValidator();
        this.concurrencyManager = concurrencyManager;
        this.responseBuilder = new ResponseBuilder();
        this.memQueue = memQueue;
        this.persistenceCoordinator = persistenceCoordinator;

        recoverOnStartup();
    }

    /**
     * Restores complete state before accepting requests.
     */
    private void recoverOnStartup() {

        concurrencyManager.acquireWriteLock();

        try {
            PersistenceCoordinator.RecoveredState recovered =
                    persistenceCoordinator.recover();

            patients.putAll(recovered.getPatients());
            queues.putAll(recovered.getQueues());

            for (Map.Entry<String, Integer> entry
                    : recovered.getCounterIndexes().entrySet()) {

                counterIndexes.put(
                        entry.getKey().toUpperCase(),
                        entry.getValue()
                );
            }

            for (QueueRecord queue : queues.values()) {
                memQueue.restoreQueue(queue);
            }

            for (PatientRecord patient : patients.values()) {
                memQueue.restorePatient(patient);
            }

            for (Map.Entry<String, Integer> entry
                    : counterIndexes.entrySet()) {

                memQueue.restoreCounterIndex(
                        entry.getKey(),
                        entry.getValue()
                );
            }

        } catch (IOException | RuntimeException e) {

            recoveryRequired = true;

            throw new IllegalStateException(
                    "HealthDesk persistence recovery failed. "
                            + "Requests cannot be accepted.",
                    e
            );

        } finally {
            concurrencyManager.releaseWriteLock();
        }
    }

    /**
     * Processes a client request.
     */
    public String process(String rawRequest) {

        if (recoveryRequired) {
            return responseBuilder.error(
                    "Persistence recovery required. Restart the server."
            );
        }

        try {
            Request request = parser.parse(rawRequest);
            validator.validate(request);

            switch (request.getCommand()) {

                case "REGISTER":
                case "NEXT_TOKEN":
                case "UPDATE":
                case "DELETE":
                    return executeWrite(request);

                case "STATUS":
                    return executeRead(request);

                default:
                    return responseBuilder.error(
                            "Unsupported command: "
                                    + request.getCommand()
                    );
            }

        } catch (IllegalArgumentException
                 | IllegalStateException e) {

            return responseBuilder.error(e.getMessage());
        }
    }

    /**
     * Prepares and commits state-changing requests.
     */
    private String executeWrite(Request request) {

        concurrencyManager.acquireWriteLock();

        try {
            if (recoveryRequired) {
                return responseBuilder.error(
                        "Persistence recovery required."
                );
            }

            switch (request.getCommand()) {

                case "REGISTER":
                    return registerPatient(request);

                case "NEXT_TOKEN":
                    return advanceToken(request);

                case "UPDATE":
                    return updatePatient(request);

                case "DELETE":
                    return deletePatient(request);

                default:
                    return responseBuilder.error(
                            "Invalid write operation"
                    );
            }

        } catch (IOException e) {

            return responseBuilder.error(
                    "Persistence failure: " + e.getMessage()
            );

        } finally {
            concurrencyManager.releaseWriteLock();
        }
    }

    /**
     * Registers a patient using a candidate state.
     */
    private String registerPatient(Request request)
            throws IOException {

        String patientId = request.getParameters().get(0);
        String name = request.getParameters().get(1);
        String department = request.getParameters().get(2);

        if (patients.containsKey(patientId)) {
            throw new IllegalStateException(
                    "Patient already exists: " + patientId
            );
        }

        String queueKey = department.toUpperCase();

        Map<String, PatientRecord> nextPatients =
                copyPatients(patients);

        Map<String, QueueRecord> nextQueues =
                copyQueues(queues);

        Map<String, Integer> nextIndexes =
                new LinkedHashMap<>(counterIndexes);

        QueueRecord queue = nextQueues.get(queueKey);

        if (queue == null) {
            queue = new QueueRecord(
                    queueKey,
                    department,
                    0,
                    0,
                    0,
                    memQueue.getCounterCount()
            );

            nextQueues.put(queueKey, queue);
        }

        int nextToken = queue.getLastIssuedToken() + 1;

        String token = department.toUpperCase()
                .replaceAll("\\s+", "") + "-" + nextToken;

        int currentIndex = nextIndexes.getOrDefault(queueKey, 0);

        int assignedIndex =
                currentIndex % memQueue.getCounterCount();

        String assignedCounter =
                "COUNTER-" + (assignedIndex + 1);

        nextIndexes.put(queueKey, assignedIndex + 1);

        PatientRecord patient = new PatientRecord(
                patientId,
                name,
                token,
                department,
                "WAITING",
                assignedCounter,
                LocalDateTime.now()
        );

        queue.setLastIssuedToken(nextToken);
        queue.setWaitingCount(queue.getWaitingCount() + 1);

        nextPatients.put(patientId, patient);

        commitCandidate(
                nextPatients,
                nextQueues,
                nextIndexes,
                patient,
                queue,
                true
        );

        return responseBuilder.success(
                "Patient registered"
                        + "|Patient ID: " + patient.getPatientID()
                        + "|Token: " + patient.getToken()
                        + "|Counter: " + patient.getAssignedCounter()
        );
    }

    /**
     * Advances to the next existing patient token.
     * Deleted token numbers are skipped.
     */
    private String advanceToken(Request request)
            throws IOException {

        String department = request.getParameters().get(0);
        String queueKey = department.toUpperCase();

        Map<String, PatientRecord> nextPatients =
                copyPatients(patients);

        Map<String, QueueRecord> nextQueues =
                copyQueues(queues);

        Map<String, Integer> nextIndexes =
                new LinkedHashMap<>(counterIndexes);

        QueueRecord queue = nextQueues.get(queueKey);

        if (queue == null) {
            throw new IllegalStateException(
                    "No waiting patient in " + department
            );
        }

        PatientRecord updatedPatient = null;
        int nextServingToken = queue.getServingToken();

        for (int tokenNumber = queue.getServingToken() + 1;
             tokenNumber <= queue.getLastIssuedToken();
             tokenNumber++) {

            String token = department.toUpperCase()
                    .replaceAll("\\s+", "") + "-" + tokenNumber;

            for (PatientRecord patient : nextPatients.values()) {

                if (patient.getToken().equals(token)) {

                    updatedPatient = copyPatient(patient);
                    updatedPatient.setStatus("IN_SERVICE");

                    nextPatients.put(
                            updatedPatient.getPatientID(),
                            updatedPatient
                    );

                    nextServingToken = tokenNumber;
                    break;
                }
            }

            if (updatedPatient != null) {
                break;
            }
        }

        if (updatedPatient == null) {

            if (queue.getWaitingCount() != 0) {
                throw new IllegalStateException(
                        "Queue state inconsistent: waiting patients "
                                + "could not be found in " + department
                );
            }

            // Remaining token numbers belong to deleted patients.
            queue.setServingToken(queue.getLastIssuedToken());

            commitCandidate(
                    nextPatients,
                    nextQueues,
                    nextIndexes,
                    null,
                    queue,
                    false
            );

            throw new IllegalStateException(
                    "No waiting patient in " + department
            );
        }

        queue.setServingToken(nextServingToken);
        queue.setWaitingCount(queue.getWaitingCount() - 1);

        commitCandidate(
                nextPatients,
                nextQueues,
                nextIndexes,
                updatedPatient,
                queue,
                false
        );

        return responseBuilder.success(
                "Serving token advanced"
                        + "|Department: " + queue.getDepartment()
                        + "|Serving token: " + queue.getServingToken()
        );
    }

    /**
     * Updates a patient, including patients evicted from E1's LRU.
     */
    private String updatePatient(Request request)
            throws IOException {

        String patientId = request.getParameters().get(0);
        String field = request.getParameters().get(1);
        String newValue = request.getParameters().get(2);

        PatientRecord existing = patients.get(patientId);

        if (existing == null) {
            throw new IllegalStateException(
                    "Patient not found: " + patientId
            );
        }

        Map<String, PatientRecord> nextPatients =
                copyPatients(patients);

        Map<String, QueueRecord> nextQueues =
                copyQueues(queues);

        Map<String, Integer> nextIndexes =
                new LinkedHashMap<>(counterIndexes);

        PatientRecord updated = nextPatients.get(patientId);

        switch (field.toUpperCase()) {

            case "NAME":
                updated.setName(newValue);
                break;

            case "STATUS":
                updated.setStatus(newValue);
                break;

            case "COUNTER":
            case "ASSIGNEDCOUNTER":
                updated.setAssignedCounter(newValue);
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported patient field: " + field
                );
        }

        commitCandidate(
                nextPatients,
                nextQueues,
                nextIndexes,
                updated,
                null,
                false
        );

        return responseBuilder.success(
                "Patient updated: " + patientId
        );
    }

    /**
     * Deletes a patient from the complete logical state.
     * E3 commits the new state before E1 cache removal.
     */
    private String deletePatient(Request request)
            throws IOException {

        String patientId = request.getParameters().get(0);

        PatientRecord existing = patients.get(patientId);

        if (existing == null) {
            throw new IllegalStateException(
                    "Patient not found: " + patientId
            );
        }

        Map<String, PatientRecord> nextPatients =
                copyPatients(patients);

        Map<String, QueueRecord> nextQueues =
                copyQueues(queues);

        Map<String, Integer> nextIndexes =
                new LinkedHashMap<>(counterIndexes);

        nextPatients.remove(patientId);

        QueueRecord updatedQueue = null;

        if (existing.getStatus().equalsIgnoreCase("WAITING")) {

            String queueKey =
                    existing.getDepartment().toUpperCase();

            updatedQueue = nextQueues.get(queueKey);

            if (updatedQueue == null
                    || updatedQueue.getWaitingCount() <= 0) {

                throw new IllegalStateException(
                        "Queue state inconsistent. Cannot delete patient."
                );
            }

            updatedQueue.setWaitingCount(
                    updatedQueue.getWaitingCount() - 1
            );
        }

        // Persist the complete state before changing E1.
        commitCandidate(
                nextPatients,
                nextQueues,
                nextIndexes,
                null,
                updatedQueue,
                false
        );

        // E3 has committed. Now remove the patient from E1.
        try {
            memQueue.deletePatient(
                    patientId,
                    existing.getToken()
            );

        } catch (RuntimeException e) {

            recoveryRequired = true;

            throw new IllegalStateException(
                    "WAL committed but E1 patient removal failed. "
                            + "Restart required for recovery.",
                    e
            );
        }

        return responseBuilder.success(
                "Patient deleted"
                        + "|Patient ID: " + patientId
                        + "|Token: " + existing.getToken()
        );
    }

    /**
     * WAL commit happens before E1 memory application.
     */
    private void commitCandidate(
            Map<String, PatientRecord> nextPatients,
            Map<String, QueueRecord> nextQueues,
            Map<String, Integer> nextIndexes,
            PatientRecord changedPatient,
            QueueRecord changedQueue,
            boolean cacheIfMissing)
            throws IOException {

        // Step 1: Durable commit.
        persistenceCoordinator.persistState(
                nextPatients,
                nextQueues,
                nextIndexes
        );

        // Step 2: Update E2's complete logical state.
        patients.clear();
        patients.putAll(nextPatients);

        queues.clear();
        queues.putAll(nextQueues);

        counterIndexes.clear();
        counterIndexes.putAll(nextIndexes);

        // Step 3: Apply the committed changes to E1.
        try {

            if (changedQueue != null) {
                memQueue.restoreQueue(changedQueue);
            }

            if (changedPatient != null) {
                memQueue.applyCommittedPatient(
                        changedPatient,
                        cacheIfMissing
                );
            }

            if (changedQueue != null) {
                Integer nextIndex = counterIndexes.get(
                        changedQueue.getDepartment().toUpperCase()
                );

                if (nextIndex != null) {
                    memQueue.restoreCounterIndex(
                            changedQueue.getDepartment(),
                            nextIndex
                    );
                }
            }

        } catch (RuntimeException e) {

            recoveryRequired = true;

            throw new IllegalStateException(
                    "WAL committed but E1 application failed. "
                            + "Restart required for recovery.",
                    e
            );
        }
    }

    /**
     * Reads complete queue state maintained by E2.
     */
    private String executeRead(Request request) {

        concurrencyManager.acquireReadLock();

        try {
            if (recoveryRequired) {
                return responseBuilder.error(
                        "Persistence recovery required."
                );
            }

            String department = request.getParameters().get(0);

            QueueRecord queue = queues.get(
                    department.toUpperCase()
            );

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

        } finally {
            concurrencyManager.releaseReadLock();
        }
    }

    /**
     * Creates a snapshot while holding the E2 write lock.
     */
    public Path createSnapshot() throws IOException {

        concurrencyManager.acquireWriteLock();

        try {
            if (recoveryRequired) {
                throw new IllegalStateException(
                        "Persistence recovery required."
                );
            }

            return persistenceCoordinator.createSnapshot(
                    patients,
                    queues,
                    counterIndexes
            );

        } finally {
            concurrencyManager.releaseWriteLock();
        }
    }

    private Map<String, PatientRecord> copyPatients(
            Map<String, PatientRecord> source) {

        Map<String, PatientRecord> copy = new LinkedHashMap<>();

        for (Map.Entry<String, PatientRecord> entry
                : source.entrySet()) {

            copy.put(
                    entry.getKey(),
                    copyPatient(entry.getValue())
            );
        }

        return copy;
    }

    private Map<String, QueueRecord> copyQueues(
            Map<String, QueueRecord> source) {

        Map<String, QueueRecord> copy = new LinkedHashMap<>();

        for (Map.Entry<String, QueueRecord> entry
                : source.entrySet()) {

            copy.put(
                    entry.getKey(),
                    copyQueue(entry.getValue())
            );
        }

        return copy;
    }

    private PatientRecord copyPatient(PatientRecord patient) {

        return new PatientRecord(
                patient.getPatientID(),
                patient.getName(),
                patient.getToken(),
                patient.getDepartment(),
                patient.getStatus(),
                patient.getAssignedCounter(),
                patient.getArrivalTime()
        );
    }

    private QueueRecord copyQueue(QueueRecord queue) {

        return new QueueRecord(
                queue.getQueueId(),
                queue.getDepartment(),
                queue.getServingToken(),
                queue.getLastIssuedToken(),
                queue.getWaitingCount(),
                queue.getActiveCounters()
        );
    }

    public ConcurrencyManager getConcurrencyManager() {
        return concurrencyManager;
    }
}
