package org.example.filesharing.services;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@Service
@Slf4j
public class SseService {

    // toi da 5 ket noi moi nguoi dung (moi tab 1 ket noi); ket noi thu 6 day ket noi cu nhat ra bang event replaced
    static final int MAX_USER_CONNECTIONS = 5;
    private static final long USER_STREAM_TIMEOUT_MS = 30 * 60 * 1000L;
    private static final long HEARTBEAT_INTERVAL_MS = 25_000L;
    private static final String EMPTY_JSON = "{}";

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> folderEmitters = new ConcurrentHashMap<>();
    private final Map<String, CopyOnWriteArrayList<SseEmitter>> annotationEmitters = new ConcurrentHashMap<>();
    private final Map<String, Deque<SseEmitter>> userEmitters = new ConcurrentHashMap<>();
    // moi lan gui chay tren thread rieng: client cham/treo khong chan thread request hay thread scheduler dung chung
    private final Executor sender;

    public SseService() {
        this(Executors.newVirtualThreadPerTaskExecutor());
    }

    SseService(Executor sender) {
        this.sender = sender;
    }

    // ── Thong bao theo nguoi dung ──────────────────────────────────────────────

    public SseEmitter subscribeUser(String userId) {
        SseEmitter emitter = new SseEmitter(USER_STREAM_TIMEOUT_MS);
        List<SseEmitter> evicted = new ArrayList<>();
        // compute giu khoa theo userId: dem va them la nguyen tu, khong vuot tran khi nhieu tab mo cung luc
        userEmitters.compute(userId, (k, queue) -> {
            Deque<SseEmitter> q = queue == null ? new ConcurrentLinkedDeque<>() : queue;
            q.addLast(emitter);
            while (q.size() > MAX_USER_CONNECTIONS) {
                evicted.add(q.pollFirst());
            }
            return q;
        });

        Runnable cleanup = () -> removeUserEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> { cleanup.run(); emitter.complete(); });
        emitter.onError(e -> cleanup.run());

        for (SseEmitter old : evicted) {
            sender.execute(() -> replace(old));
        }
        // emitter chua gan vao response: send chi dua vao bo dem, khong ghi mang
        try {
            emitter.send(SseEmitter.event().name("ready").data(EMPTY_JSON));
        } catch (IOException | IllegalStateException e) {
            removeUserEmitter(userId, emitter);
        }
        return emitter;
    }

    /** Gui event toi moi ket noi cua nguoi dung; emitter loi bi go, du lieu da luu nen khong gui lai. */
    public void sendToUser(String userId, String eventName, Object data) {
        Deque<SseEmitter> emitters = userEmitters.get(userId);
        if (emitters == null) return;
        for (SseEmitter emitter : emitters) {
            sender.execute(() -> sendOrDrop(userId, emitter, SseEmitter.event().name(eventName).data(data)));
        }
    }

    // comment ping giu ket noi qua proxy va phat hien ket noi chet
    @Scheduled(fixedDelay = HEARTBEAT_INTERVAL_MS)
    public void heartbeat() {
        userEmitters.forEach((userId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                sender.execute(() -> sendOrDrop(userId, emitter, SseEmitter.event().comment("ping")));
            }
        });
    }

    int userConnectionCount(String userId) {
        Deque<SseEmitter> emitters = userEmitters.get(userId);
        return emitters == null ? 0 : emitters.size();
    }

    private void sendOrDrop(String userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (Exception e) {
            log.debug("[SSE] user emitter dead userId={} errorType={}", userId, e.getClass().getSimpleName());
            removeUserEmitter(userId, emitter);
        }
    }

    private void replace(SseEmitter old) {
        try {
            old.send(SseEmitter.event().name("replaced").data(EMPTY_JSON));
        } catch (Exception e) {
            log.debug("[SSE] replaced event failed errorType={}", e.getClass().getSimpleName());
        }
        try {
            old.complete();
        } catch (Exception e) {
            log.debug("[SSE] complete replaced emitter failed errorType={}", e.getClass().getSimpleName());
        }
    }

    private void removeUserEmitter(String userId, SseEmitter emitter) {
        userEmitters.computeIfPresent(userId, (k, q) -> {
            q.remove(emitter);
            return q.isEmpty() ? null : q;
        });
    }

    // ── Folder asset-status SSE ───────────────────────────────────────────────

    public SseEmitter subscribe(String folderId) {
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L); // 30 min timeout

        folderEmitters.computeIfAbsent(folderId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> {
            CopyOnWriteArrayList<SseEmitter> list = folderEmitters.get(folderId);
            if (list != null) {
                list.remove(emitter);
                if (list.isEmpty()) folderEmitters.remove(folderId);
            }
        };

        emitter.onCompletion(cleanup);
        // complete() khi het han de tranh AsyncRequestTimeoutException bi log ERROR; client tu reconnect
        emitter.onTimeout(() -> { cleanup.run(); emitter.complete(); });
        emitter.onError(e -> cleanup.run());

        return emitter;
    }

    public void sendAssetStatusUpdate(String folderId, Object data) {
        CopyOnWriteArrayList<SseEmitter> emitters = folderEmitters.get(folderId);
        if (emitters == null || emitters.isEmpty()) return;

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("asset-status").data(data));
            } catch (IOException e) {
                log.debug("SSE emitter dead for folder {}, removing", folderId);
                emitters.remove(emitter);
            }
        }
    }

    // ── Annotation realtime SSE ───────────────────────────────────────────────

    /**
     * Subscribe to realtime annotation events for a given asset.
     * Timeout 30 minutes — client should reconnect if needed.
     */
    public SseEmitter subscribeToAnnotation(String assetId) {
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L);

        annotationEmitters.computeIfAbsent(assetId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> removeAnnotationEmitter(assetId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> { cleanup.run(); emitter.complete(); });
        emitter.onError(e -> cleanup.run());

        return emitter;
    }

    /**
     * Broadcast an annotation event to all subscribers of the given asset.
     * Called from AnnotationsServiceImpl after each mutation (create/edit/resolve/reopen/delete).
     */
    public void publishAnnotationEvent(String assetId, Object eventData) {
        if (assetId == null) return;
        CopyOnWriteArrayList<SseEmitter> emitters = annotationEmitters.get(assetId);
        if (emitters == null || emitters.isEmpty()) {
            log.info("[SSE] No subscribers for assetId={}, event dropped", assetId);
            return;
        }

        log.info("[SSE] Broadcasting annotation event to assetId={}, subscribers={}", assetId, emitters.size());
        List<SseEmitter> dead = new ArrayList<>();
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("annotation-update").data(eventData));
            } catch (IOException e) {
                log.info("[SSE] Dead emitter for assetId={}, removing", assetId);
                dead.add(emitter);
            } catch (Exception e) {
                log.warn("[SSE] Unexpected error for assetId={}", assetId, e);
                dead.add(emitter);
            }
        }
        emitters.removeAll(dead);
    }

    private void removeAnnotationEmitter(String assetId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = annotationEmitters.get(assetId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) annotationEmitters.remove(assetId);
        }
    }
}
