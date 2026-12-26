package com.oglcnkrty.vigil.monitor;

import java.util.List;

import com.oglcnkrty.vigil.common.CurrentUser;
import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorRequest;
import com.oglcnkrty.vigil.monitor.MonitorDtos.MonitorResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/monitors")
class MonitorController {

	private final MonitorService service;

	MonitorController(MonitorService service) {
		this.service = service;
	}

	@GetMapping
	List<MonitorResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(CurrentUser.id(jwt));
	}

	@GetMapping("/{id}")
	MonitorResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.get(CurrentUser.id(jwt), id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	MonitorResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MonitorRequest request) {
		return service.create(CurrentUser.id(jwt), request);
	}

	@PutMapping("/{id}")
	MonitorResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@Valid @RequestBody MonitorRequest request) {
		return service.update(CurrentUser.id(jwt), id, request);
	}

	@PostMapping("/{id}/pause")
	MonitorResponse pause(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.setPaused(CurrentUser.id(jwt), id, true);
	}

	@PostMapping("/{id}/resume")
	MonitorResponse resume(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.setPaused(CurrentUser.id(jwt), id, false);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.delete(CurrentUser.id(jwt), id);
	}
}
