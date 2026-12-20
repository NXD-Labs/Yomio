package com.code.DayTracker.services;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class ReleaseEventStream {
    private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean submissionsChanged = new AtomicBoolean();
    private final Set<Long> changedIds = new HashSet<>();
    private final int maxConnections;
    private final int maxPerUser;
    private Instant lastHeartbeat = Instant.MIN;

    public ReleaseEventStream(@Value("${app.release-stream.max-connections:200}") int maxConnections,
                              @Value("${app.release-stream.max-per-user:4}") int maxPerUser) {
        this.maxConnections = Math.max(1, maxConnections);
        this.maxPerUser = Math.max(1, maxPerUser);
    }

    public synchronized SseEmitter subscribe(String username, Instant expiresAt, boolean administrator) {
        if (subscribers.size() >= maxConnections || subscribers.stream()
                .filter(s -> s.username().equals(username)).count() >= maxPerUser) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many release streams");
        }
        long timeout = Math.min(Duration.ofHours(1).toMillis(), Duration.between(Instant.now(), expiresAt).toMillis());
        if (timeout <= 0) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        SseEmitter emitter = new SseEmitter(timeout);
        Subscriber subscriber = new Subscriber(username, emitter, Instant.now().plusMillis(timeout), administrator);
        emitter.onCompletion(() -> subscribers.remove(subscriber));
        emitter.onTimeout(() -> close(subscriber));
        emitter.onError(error -> subscribers.remove(subscriber));
        subscribers.add(subscriber);
        send(subscriber, SseEmitter.event().name("ready").data("connected"));
        return emitter;
    }

    @EventListener
    public void releaseChanged(ReleaseCatalogChanged event) {
        // Coalesce updates between dispatches. If no one is connected, the next client hydrates from REST.
        if (subscribers.isEmpty()) return;
        synchronized (changedIds) {
            changedIds.addAll(event.mediaIds());
        }
    }

    @TransactionalEventListener
    public void submissionsChanged(CatalogSubmissionsChanged event) {
        submissionsChanged.set(true);
    }

    @Scheduled(fixedDelay = 5000)
    public void dispatch() {
        List<Long> ids;
        synchronized (changedIds) {
            ids = new ArrayList<>(changedIds);
            changedIds.clear();
        }
        boolean reviewChanged = submissionsChanged.getAndSet(false);
        Instant now = Instant.now();
        boolean heartbeat = !now.isBefore(lastHeartbeat.plusSeconds(20));
        if (heartbeat) lastHeartbeat = now;
        for (Subscriber subscriber : subscribers) {
            if (!now.isBefore(subscriber.expiresAt())) {
                close(subscriber);
                continue;
            }
            if (!ids.isEmpty()) send(subscriber, SseEmitter.event().name("release-updated").data(ids, MediaType.APPLICATION_JSON));
            if (reviewChanged && subscriber.administrator()) {
                send(subscriber, SseEmitter.event().name("catalog-submissions-updated").data("changed"));
            } else if (ids.isEmpty() && heartbeat) {
                send(subscriber, SseEmitter.event().comment("keepalive"));
            }
        }
    }

    private void send(Subscriber subscriber, SseEmitter.SseEventBuilder event) {
        try {
            subscriber.emitter().send(event);
        } catch (IOException | IllegalStateException exception) {
            // Container callbacks clean up disconnected clients; no access to the database is required.
            subscribers.remove(subscriber);
            subscriber.emitter().complete();
        }
    }

    private void close(Subscriber subscriber) {
        subscribers.remove(subscriber);
        subscriber.emitter().complete();
    }

    private record Subscriber(String username, SseEmitter emitter, Instant expiresAt, boolean administrator) {}
}
