package com.oglcnkrty.vigil.notify;

import java.util.List;

import com.oglcnkrty.vigil.common.CurrentUser;
import com.oglcnkrty.vigil.notify.ChannelService.ChannelRequest;
import com.oglcnkrty.vigil.notify.ChannelService.ChannelResponse;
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
@RequestMapping("/api/channels")
class ChannelController {

	private final ChannelService service;

	ChannelController(ChannelService service) {
		this.service = service;
	}

	@GetMapping
	List<ChannelResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(CurrentUser.id(jwt));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ChannelResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChannelRequest request) {
		return service.create(CurrentUser.id(jwt), request);
	}

	@PutMapping("/{id}")
	ChannelResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@Valid @RequestBody ChannelRequest request) {
		return service.update(CurrentUser.id(jwt), id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.delete(CurrentUser.id(jwt), id);
	}

	@PostMapping("/{id}/test")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void test(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.sendTest(CurrentUser.id(jwt), id);
	}
}
