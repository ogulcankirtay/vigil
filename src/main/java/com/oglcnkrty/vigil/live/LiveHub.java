package com.oglcnkrty.vigil.live;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.oglcnkrty.vigil.common.CurrentUser;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events: every check result is pushed to the owner's open dashboards.
 * Connections are held per instance; behind several instances you would fan events out
 * through Postgres LISTEN/NOTIFY or a broker (see README).
 */
@RestController
class LiveHub {

	private static final long TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

	private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

	LiveHub(MeterRegistry meters) {
		meters.gauge("vigil.live.connections", emitters, e -> e.values().stream().mapToInt(List::size).sum());
	}

	@GetMapping(path = "/api/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	SseEmitter subscribe(@AuthenticationPrincipal Jwt jwt) {
		long userId = CurrentUser.id(jwt);
		SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
		List<SseEmitter> list = emitters.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>());
		list.add(emitter);
		Runnable remove = () -> list.remove(emitter);
		emitter.onCompletion(remove);
		emitter.onTimeout(remove);
		emitter.onError(e -> remove.run());
		send(list, emitter, SseEmitter.event().name("ready").data("ok"));
		return emitter;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	void onMonitorChanged(MonitorChangedEvent event) {
		List<SseEmitter> list = emitters.get(event.ownerId());
		if (list == null) {
			return;
		}
		for (SseEmitter emitter : list) {
			send(list, emitter, SseEmitter.event().name("monitor").data(event.monitor(), MediaType.APPLICATION_JSON));
		}
	}

	/** Comments keep idle connections open through proxies and reveal dead clients. */
	@Scheduled(fixedRate = 25_000)
	void keepAlive() {
		emitters.values().forEach(list -> list.forEach(e -> send(list, e, SseEmitter.event().comment("ping"))));
	}

	private static void send(List<SseEmitter> list, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
		try {
			emitter.send(event);
		}
		catch (IOException | IllegalStateException e) {
			list.remove(emitter);
		}
	}
}
