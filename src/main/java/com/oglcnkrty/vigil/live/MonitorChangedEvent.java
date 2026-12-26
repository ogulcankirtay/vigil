package com.oglcnkrty.vigil.live;

import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorResponse;

/**
 * Published inside the check transaction; delivered to browsers only after commit.
 */
public record MonitorChangedEvent(long ownerId, MonitorResponse monitor) {
}
