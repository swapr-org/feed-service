package app.swapr.feed.service;

import app.swapr.feed.dto.FeedPage;
import app.swapr.feed.exception.ConflictException;
import app.swapr.feed.exception.UpstreamUnavailableException;
import app.swapr.feed.exception.ValidationException;
import java.util.UUID;

/** Recommends listings to a user. */
public interface FeedService {

  /** Returns a page of the viewer's feed, best match first. */
  FeedPage feed(UUID viewerId, String bearerToken, String cursor, String limit)
      throws ValidationException, ConflictException, UpstreamUnavailableException;
}
