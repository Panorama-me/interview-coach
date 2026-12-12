package cn.interview.coach;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
class Progress {
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> streams = new ConcurrentHashMap<>();

    SseEmitter subscribe(UUID session) {
        var emitter = new SseEmitter(180000L);
        streams.compute(session, (key, existing) -> {
            var list = existing == null ? new CopyOnWriteArrayList<SseEmitter>() : existing;
            list.add(emitter);
            return list;
        });
        emitter.onCompletion(() -> streams.computeIfPresent(session, (key, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        }));
        try {
            emitter.send(SseEmitter.event().comment("connected"));
        } catch (IOException unavailable) {
            emitter.completeWithError(unavailable);
        }
        return emitter;
    }

    void send(UUID session, String message) {
        var list = streams.get(session);
        if (list == null) return;
        for (var client : list) {
            try {
                client.send(SseEmitter.event().data(message));
            } catch (IOException | IllegalStateException ignored) {
                // A disconnected progress view must not interrupt a database transaction.
                list.remove(client);
            }
        }
    }
}
