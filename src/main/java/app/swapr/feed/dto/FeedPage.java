package app.swapr.feed.dto;

import java.util.List;

/** One page of the feed, best match first. */
public record FeedPage(List<FeedItem> items, String nextCursor) {
}
