package app.swapr.feed.dto;

import java.util.Set;
import java.util.UUID;

/** The IDs of every listing a user has dismissed. */
public record DismissedListingIds(Set<UUID> listingIds) {

  /** Rejects a response without the IDs. */
  public DismissedListingIds {
    listingIds = Set.copyOf(listingIds);
  }
}
