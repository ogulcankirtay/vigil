package com.oglcnkrty.vigil;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

/**
 * A tiny local HTTP server whose answer tests can change at runtime. Serves as the
 * monitored website and as a webhook receiver.
 */
public final class FakeHttpTarget implements AutoCloseable {

	private final HttpServer server;
	private volatile int status = 200;
	private volatile String body = "<html>All systems go</html>";
	private final List<String> received = new CopyOnWriteArrayList<>();

	public FakeHttpTarget() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
		server.createContext("/", exchange -> {
			received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
	}

	public String url(String path) {
		return "http://127.0.0.1:" + server.getAddress().getPort() + path;
	}

	public int port() {
		return server.getAddress().getPort();
	}

	public void respond(int status, String body) {
		this.status = status;
		this.body = body;
	}

	public List<String> received() {
		return received;
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
