package app.swapr.feed.dto;

import java.util.UUID;

/** A recommended listing and how far away it is. */
public record FeedItem(UUID listingId, int distanceKm) {
}
