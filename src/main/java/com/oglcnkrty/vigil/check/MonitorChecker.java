package com.oglcnkrty.vigil.check;

import com.oglcnkrty.vigil.monitor.MonitorType;

/**
 * One implementation per monitor type. Implementations block (they run on virtual
 * threads) and must never throw: every problem is a failed {@link CheckOutcome}.
 */
public interface MonitorChecker {

	boolean supports(MonitorType type);

	CheckOutcome check(MonitorTarget target);
}
