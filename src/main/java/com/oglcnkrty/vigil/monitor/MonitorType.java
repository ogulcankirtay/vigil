package com.oglcnkrty.vigil.monitor;

public enum MonitorType {
	/** HTTP(S) request; healthy when the status code matches. */
	HTTP,
	/** HTTP(S) request; healthy when the status matches and the body contains a keyword. */
	KEYWORD,
	/** TCP connect to host:port. */
	TCP,
	/** Passive: healthy while the monitored job keeps calling its ping URL. */
	HEARTBEAT
}
