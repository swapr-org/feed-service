package app.swapr.feed.controller;

import app.swapr.feed.dto.FeedPage;
import app.swapr.feed.exception.ConflictException;
import app.swapr.feed.exception.UpstreamUnavailableException;
import app.swapr.feed.exception.ValidationException;
import app.swapr.feed.service.FeedService;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/feed")
class FeedController {

  private final FeedService feedService;

  FeedController(FeedService feedService) {
    this.feedService = feedService;
  }

  @GetMapping
  FeedPage feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String limit)
      throws ValidationException, ConflictException, UpstreamUnavailableException {
    return feedService.feed(UUID.fromString(jwt.getSubject()), jwt.getTokenValue(), cursor, limit);
  }
}
