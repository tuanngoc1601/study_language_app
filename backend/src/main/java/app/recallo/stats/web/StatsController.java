package app.recallo.stats.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.stats.application.OverviewService;
import app.recallo.stats.web.StatsDtos.Overview;
import io.swagger.v3.oas.annotations.Operation;

@RestController
class StatsController {

	private final OverviewService overview;

	StatsController(OverviewService overview) {
		this.overview = overview;
	}

	@GetMapping("/api/v1/stats/overview")
	@Operation(operationId = "getOverview")
	Overview overview(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String timeZone) {
		return overview.overview(user.id(), timeZone);
	}

}
