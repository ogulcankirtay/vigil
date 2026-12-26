package com.oglcnkrty.vigil.statuspage;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface StatusPageRepository extends JpaRepository<StatusPage, Long> {

	List<StatusPage> findByOwnerIdOrderByTitleAsc(Long ownerId);

	Optional<StatusPage> findByIdAndOwnerId(Long id, Long ownerId);

	Optional<StatusPage> findBySlug(String slug);

	boolean existsBySlug(String slug);
}
