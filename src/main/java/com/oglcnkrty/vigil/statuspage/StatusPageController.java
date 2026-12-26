package com.oglcnkrty.vigil.statuspage;

import java.time.Duration;
import java.util.List;

import com.oglcnkrty.vigil.common.CurrentUser;
import com.oglcnkrty.vigil.statuspage.StatusPageService.PublicStatusPage;
import com.oglcnkrty.vigil.statuspage.StatusPageService.StatusPageRequest;
import com.oglcnkrty.vigil.statuspage.StatusPageService.StatusPageResponse;
import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class StatusPageController {

	private final StatusPageService service;

	StatusPageController(StatusPageService service) {
		this.service = service;
	}

	@GetMapping("/api/status-pages")
	List<StatusPageResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(CurrentUser.id(jwt));
	}

	@PostMapping("/api/status-pages")
	@ResponseStatus(HttpStatus.CREATED)
	StatusPageResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StatusPageRequest request) {
		return service.create(CurrentUser.id(jwt), request);
	}

	@PutMapping("/api/status-pages/{id}")
	StatusPageResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@Valid @RequestBody StatusPageRequest request) {
		return service.update(CurrentUser.id(jwt), id, request);
	}

	@DeleteMapping("/api/status-pages/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.delete(CurrentUser.id(jwt), id);
	}

	/** Public and cacheable for a short while: status pages get traffic spikes exactly during outages. */
	@GetMapping("/api/public/status-pages/{slug}")
	ResponseEntity<PublicStatusPage> publicView(@PathVariable String slug) {
		return ResponseEntity.ok()
			.cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic())
			.body(service.publicView(slug));
	}
}
