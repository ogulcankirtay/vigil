package com.oglcnkrty.vigil.check;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

import com.oglcnkrty.vigil.config.VigilProperties;

import org.springframework.stereotype.Component;

/**
 * Server-side request forgery protection: on a shared instance users must not be able
 * to make the server probe its own network (cloud metadata endpoints, databases...).
 */
@Component
public class TargetGuard {

	private final boolean allowPrivate;

	public TargetGuard(VigilProperties properties) {
		this.allowPrivate = properties.checks().allowPrivateTargets();
	}

	/** Resolves the host and returns an address that is safe to connect to. */
	public InetAddress resolve(String host) throws UnknownHostException, BlockedTargetException {
		InetAddress[] addresses = InetAddress.getAllByName(host);
		if (!allowPrivate) {
			for (InetAddress address : addresses) {
				if (isPrivate(address)) {
					throw new BlockedTargetException(host + " resolves to a private address");
				}
			}
		}
		return addresses[0];
	}

	public static boolean isPrivate(InetAddress a) {
		if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
				|| a.isMulticastAddress()) {
			return true;
		}
		byte[] b = a.getAddress();
		if (a instanceof Inet6Address) {
			return (b[0] & 0xFE) == 0xFC; // fc00::/7 unique local
		}
		int first = b[0] & 0xFF;
		int second = b[1] & 0xFF;
		return first == 0 // 0.0.0.0/8
				|| (first == 100 && second >= 64 && second <= 127) // 100.64.0.0/10 carrier-grade NAT
				|| (first == 198 && (second == 18 || second == 19)); // 198.18.0.0/15 benchmarking
	}

	public static class BlockedTargetException extends Exception {

		public BlockedTargetException(String message) {
			super(message);
		}
	}
}
