package com.oglcnkrty.vigil.notify;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.regex.Pattern;

import com.oglcnkrty.vigil.common.BadRequestException;
import com.oglcnkrty.vigil.common.NotFoundException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChannelService {

	public record ChannelRequest(
			@NotNull ChannelType type,
			@NotBlank @Size(max = 100) String name,
			@NotBlank @Size(max = 2048) String target,
			@Size(max = 255) String secret,
			Boolean enabled) {
	}

	/** Secrets are write-only: responses only say whether one is set. */
	public record ChannelResponse(Long id, ChannelType type, String name, String target, boolean hasSecret,
			boolean enabled) {

		static ChannelResponse of(NotificationChannel c) {
			return new ChannelResponse(c.getId(), c.getType(), c.getName(), c.getTarget(),
					c.getSecret() != null && !c.getSecret().isBlank(), c.isEnabled());
		}
	}

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
	private static final Pattern TELEGRAM_CHAT = Pattern.compile("^-?\\d+$|^@\\w{5,}$");

	private final ChannelRepository channels;
	private final NotificationOutbox outbox;
	private final Clock clock;

	ChannelService(ChannelRepository channels, NotificationOutbox outbox, Clock clock) {
		this.channels = channels;
		this.outbox = outbox;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<ChannelResponse> list(long ownerId) {
		return channels.findByOwnerIdOrderByNameAsc(ownerId).stream().map(ChannelResponse::of).toList();
	}

	@Transactional
	public ChannelResponse create(long ownerId, ChannelRequest request) {
		NotificationChannel channel = new NotificationChannel(ownerId, request.type(), clock.instant());
		apply(channel, request);
		return ChannelResponse.of(channels.save(channel));
	}

	@Transactional
	public ChannelResponse update(long ownerId, long id, ChannelRequest request) {
		NotificationChannel channel = find(ownerId, id);
		if (request.type() != channel.getType()) {
			throw new BadRequestException("The type of a channel cannot be changed");
		}
		apply(channel, request);
		return ChannelResponse.of(channel);
	}

	@Transactional
	public void delete(long ownerId, long id) {
		channels.delete(find(ownerId, id));
	}

	@Transactional
	public void sendTest(long ownerId, long id) {
		NotificationChannel channel = find(ownerId, id);
		outbox.enqueueTest(channel.getId(), channel.getName());
	}

	private NotificationChannel find(long ownerId, long id) {
		return channels.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new NotFoundException("Channel"));
	}

	private static void apply(NotificationChannel channel, ChannelRequest r) {
		String target = r.target().trim();
		switch (r.type()) {
			case EMAIL -> require(EMAIL.matcher(target).matches(), "target must be an e-mail address");
			case WEBHOOK, SLACK, DISCORD -> require(isHttpUrl(target), "target must be an http(s) URL");
			case TELEGRAM -> {
				require(TELEGRAM_CHAT.matcher(target).matches(), "target must be a Telegram chat id");
				boolean hasSecret = (r.secret() != null && !r.secret().isBlank()) || channel.getSecret() != null;
				require(hasSecret, "secret (the bot token) is required for Telegram");
			}
		}
		channel.setName(r.name().trim());
		channel.setTarget(target);
		if (r.secret() != null && !r.secret().isBlank()) {
			channel.setSecret(r.secret().trim());
		}
		if (r.enabled() != null) {
			channel.setEnabled(r.enabled());
		}
	}

	private static boolean isHttpUrl(String value) {
		try {
			URI uri = URI.create(value);
			return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) && uri.getHost() != null;
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new BadRequestException(message);
		}
	}
}
