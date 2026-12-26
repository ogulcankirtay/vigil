package com.oglcnkrty.vigil.check;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import com.oglcnkrty.vigil.check.TargetGuard.BlockedTargetException;
import com.oglcnkrty.vigil.monitor.MonitorType;

import org.springframework.stereotype.Component;

@Component
class TcpChecker implements MonitorChecker {

	private final TargetGuard guard;

	TcpChecker(TargetGuard guard) {
		this.guard = guard;
	}

	@Override
	public boolean supports(MonitorType type) {
		return type == MonitorType.TCP;
	}

	@Override
	public CheckOutcome check(MonitorTarget target) {
		long started = System.nanoTime();
		try {
			// Connect to the address the guard approved, not to a second DNS answer.
			InetAddress address = guard.resolve(target.host());
			try (Socket socket = new Socket()) {
				socket.connect(new InetSocketAddress(address, target.port()), target.timeoutMs());
			}
			int ms = (int) ((System.nanoTime() - started) / 1_000_000);
			return CheckOutcome.up(ms, null, "Port " + target.port() + " open", null);
		}
		catch (BlockedTargetException e) {
			return CheckOutcome.down(null, null, "Blocked: " + e.getMessage());
		}
		catch (UnknownHostException e) {
			return CheckOutcome.down(null, null, "DNS lookup failed: " + e.getMessage());
		}
		catch (SocketTimeoutException e) {
			return CheckOutcome.down(target.timeoutMs(), null, "Timed out after " + target.timeoutMs() + " ms");
		}
		catch (IOException e) {
			return CheckOutcome.down(null, null, "Connection failed: " + e.getMessage());
		}
	}
}
