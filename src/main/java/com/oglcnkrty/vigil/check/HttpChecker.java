package com.oglcnkrty.vigil.check;

import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;

import com.oglcnkrty.vigil.check.TargetGuard.BlockedTargetException;
import com.oglcnkrty.vigil.monitor.ExpectedStatus;
import com.oglcnkrty.vigil.monitor.MonitorType;

import org.springframework.stereotype.Component;

/**
 * HTTP and keyword checks. Redirects are followed manually so every hop passes the
 * {@link TargetGuard}; the leaf certificate's expiry is captured for HTTPS targets.
 */
@Component
class HttpChecker implements MonitorChecker {

	static final String USER_AGENT = "Vigil-Monitor/0.1 (+https://github.com/ogulcankirtay/vigil)";
	private static final int MAX_REDIRECTS = 5;
	private static final int MAX_BODY_BYTES = 1024 * 1024;

	private final TargetGuard guard;
	private final HttpClient client;

	HttpChecker(TargetGuard guard) {
		this.guard = guard;
		this.client = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NEVER)
			.connectTimeout(Duration.ofSeconds(10))
			.build();
	}

	@Override
	public boolean supports(MonitorType type) {
		return type == MonitorType.HTTP || type == MonitorType.KEYWORD;
	}

	@Override
	public CheckOutcome check(MonitorTarget target) {
		long started = System.nanoTime();
		try {
			URI uri = URI.create(target.url());
			String method = target.httpMethod();
			for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
				guard.resolve(uri.getHost());
				HttpRequest request = HttpRequest.newBuilder(uri)
					.timeout(Duration.ofMillis(target.timeoutMs()))
					.header("User-Agent", USER_AGENT)
					.method(method, HttpRequest.BodyPublishers.noBody())
					.build();
				HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
				int status = response.statusCode();
				Optional<String> location = response.headers().firstValue("Location");
				if (isRedirect(status) && location.isPresent()) {
					response.body().close();
					uri = uri.resolve(location.get());
					if (status == 303) {
						method = "GET";
					}
					continue;
				}
				return evaluate(target, response, elapsedMs(started));
			}
			return CheckOutcome.down(elapsedMs(started), null, "Too many redirects");
		}
		catch (BlockedTargetException e) {
			return CheckOutcome.down(null, null, "Blocked: " + e.getMessage());
		}
		catch (HttpConnectTimeoutException e) {
			return CheckOutcome.down(elapsedMs(started), null, "Connection timed out");
		}
		catch (HttpTimeoutException e) {
			return CheckOutcome.down(elapsedMs(started), null, "Timed out after " + target.timeoutMs() + " ms");
		}
		catch (UnknownHostException e) {
			return CheckOutcome.down(null, null, "DNS lookup failed: " + e.getMessage());
		}
		catch (ConnectException e) {
			return CheckOutcome.down(elapsedMs(started), null, "Connection refused");
		}
		catch (SSLException e) {
			return CheckOutcome.down(elapsedMs(started), null, "TLS error: " + e.getMessage());
		}
		catch (IOException e) {
			return CheckOutcome.down(elapsedMs(started), null, "I/O error: " + e.getMessage());
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return CheckOutcome.down(null, null, "Check interrupted");
		}
		catch (RuntimeException e) {
			return CheckOutcome.down(null, null, "Check failed: " + e.getMessage());
		}
	}

	private CheckOutcome evaluate(MonitorTarget target, HttpResponse<InputStream> response, int headersMs)
			throws IOException {
		int status = response.statusCode();
		Instant sslExpiresAt = certificateExpiry(response.sslSession());
		String body = null;
		try (InputStream in = response.body()) {
			if (target.type() == MonitorType.KEYWORD) {
				body = new String(in.readNBytes(MAX_BODY_BYTES), StandardCharsets.UTF_8);
			}
			else {
				in.transferTo(OutputStreamSink.INSTANCE);
			}
		}
		if (!ExpectedStatus.parse(target.expectedStatus()).matches(status)) {
			return CheckOutcome.down(headersMs, status, "Unexpected status " + status);
		}
		if (target.type() == MonitorType.KEYWORD && !body.contains(target.keyword())) {
			return CheckOutcome.down(headersMs, status, "Keyword \"" + target.keyword() + "\" not found");
		}
		return CheckOutcome.up(headersMs, status, "HTTP " + status, sslExpiresAt);
	}

	private static Instant certificateExpiry(Optional<SSLSession> session) {
		if (session.isEmpty()) {
			return null;
		}
		try {
			Certificate[] chain = session.get().getPeerCertificates();
			if (chain.length > 0 && chain[0] instanceof X509Certificate leaf) {
				return leaf.getNotAfter().toInstant();
			}
		}
		catch (SSLPeerUnverifiedException ignored) {
			// no certificate to report
		}
		return null;
	}

	private static boolean isRedirect(int status) {
		return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
	}

	private static int elapsedMs(long startedNanos) {
		return (int) ((System.nanoTime() - startedNanos) / 1_000_000);
	}

	/** Discards the body; we only read it so the connection can be reused. */
	private static final class OutputStreamSink extends java.io.OutputStream {

		static final OutputStreamSink INSTANCE = new OutputStreamSink();

		@Override
		public void write(int b) {
		}

		@Override
		public void write(byte[] b, int off, int len) {
		}
	}
}
