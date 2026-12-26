package com.oglcnkrty.vigil.notify;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.oglcnkrty.vigil.check.TargetGuard;
import com.oglcnkrty.vigil.config.VigilProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

/**
 * The built-in channel types. Adding a channel type means adding one bean here.
 */
@Configuration
class Senders {

	@Bean
	RestClient notificationRestClient() {
		HttpClient httpClient = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(5))
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(Duration.ofSeconds(10));
		return RestClient.builder().requestFactory(factory).build();
	}

	@Bean
	NotificationSender emailSender(JavaMailSender mail, VigilProperties properties) {
		return new NotificationSender() {
			public ChannelType type() {
				return ChannelType.EMAIL;
			}

			public void send(Delivery d) {
				SimpleMailMessage message = new SimpleMailMessage();
				message.setFrom(properties.notifications().fromAddress());
				message.setTo(d.target());
				message.setSubject(d.subject());
				message.setText(d.body());
				mail.send(message);
			}
		};
	}

	@Bean
	NotificationSender webhookSender(RestClient notificationRestClient, TargetGuard guard) {
		return new NotificationSender() {
			public ChannelType type() {
				return ChannelType.WEBHOOK;
			}

			public void send(Delivery d) throws Exception {
				Map<String, Object> payload = new LinkedHashMap<>();
				payload.put("event", d.eventType());
				payload.put("monitorId", d.monitorId());
				payload.put("subject", d.subject());
				payload.put("message", d.body());
				post(notificationRestClient, guard, d.target(), payload);
			}
		};
	}

	@Bean
	NotificationSender slackSender(RestClient notificationRestClient, TargetGuard guard) {
		return new NotificationSender() {
			public ChannelType type() {
				return ChannelType.SLACK;
			}

			public void send(Delivery d) throws Exception {
				post(notificationRestClient, guard, d.target(), Map.of("text", "*" + d.subject() + "*\n" + d.body()));
			}
		};
	}

	@Bean
	NotificationSender discordSender(RestClient notificationRestClient, TargetGuard guard) {
		return new NotificationSender() {
			public ChannelType type() {
				return ChannelType.DISCORD;
			}

			public void send(Delivery d) throws Exception {
				String content = "**" + d.subject() + "**\n" + d.body();
				if (content.length() > 2000) { // Discord's message limit
					content = content.substring(0, 1997) + "...";
				}
				post(notificationRestClient, guard, d.target(), Map.of("content", content));
			}
		};
	}

	@Bean
	NotificationSender telegramSender(RestClient notificationRestClient) {
		return new NotificationSender() {
			public ChannelType type() {
				return ChannelType.TELEGRAM;
			}

			public void send(Delivery d) {
				notificationRestClient.post()
					.uri("https://api.telegram.org/bot{token}/sendMessage", d.secret())
					.contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("chat_id", d.target(), "text", d.subject() + "\n\n" + d.body()))
					.retrieve()
					.toBodilessEntity();
			}
		};
	}

	/** Webhook URLs are user input too, so they pass the same SSRF guard as monitors. */
	private static void post(RestClient client, TargetGuard guard, String url, Object body) throws Exception {
		guard.resolve(URI.create(url).getHost());
		client.post().uri(URI.create(url)).contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
			.toBodilessEntity();
	}
}
