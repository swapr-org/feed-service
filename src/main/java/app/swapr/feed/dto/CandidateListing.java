package app.swapr.feed.dto;

import java.util.Objects;
import java.util.UUID;

/** A listing that can be recommended, with its exact distance from the viewer. */
public record CandidateListing(UUID id, UUID categoryId, double distanceMetres) {

  /** Rejects a listing without an ID or a category. */
  public CandidateListing {
    Objects.requireNonNull(id);
    Objects.requireNonNull(categoryId);
  }
}
