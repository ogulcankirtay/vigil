package com.oglcnkrty.vigil.notify;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelRepository extends JpaRepository<NotificationChannel, Long> {

	List<NotificationChannel> findByOwnerIdOrderByNameAsc(Long ownerId);

	Optional<NotificationChannel> findByIdAndOwnerId(Long id, Long ownerId);

	long countByIdInAndOwnerId(Collection<Long> ids, Long ownerId);
}
