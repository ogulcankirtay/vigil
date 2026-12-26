package com.oglcnkrty.vigil.monitor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MonitorRepository extends JpaRepository<Monitor, Long> {

	List<Monitor> findByOwnerIdOrderByNameAsc(Long ownerId);

	Optional<Monitor> findByIdAndOwnerId(Long id, Long ownerId);

	long countByOwnerId(Long ownerId);

	long countByIdInAndOwnerId(Collection<Long> ids, Long ownerId);

	List<Monitor> findByIdIn(Collection<Long> ids);

	/** Serialises result recording per monitor across threads and instances. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Monitor m where m.id = :id")
	Optional<Monitor> findByIdForUpdate(Long id);
}
