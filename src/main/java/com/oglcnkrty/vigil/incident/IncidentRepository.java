package com.oglcnkrty.vigil.incident;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

	Optional<Incident> findByMonitorIdAndResolvedAtIsNull(Long monitorId);

	List<Incident> findByMonitorIdOrderByStartedAtDesc(Long monitorId, Limit limit);

	@Query("""
			select i from Incident i
			where i.monitorId in :monitorIds and (i.resolvedAt is null or i.resolvedAt >= :since)
			order by i.startedAt desc""")
	List<Incident> findRecent(Collection<Long> monitorIds, Instant since);
}
