package app.swapr.feed.config;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.CandidateListings;
import app.swapr.feed.dto.CategoryNode;
import app.swapr.feed.dto.DismissedListingIds;
import app.swapr.feed.dto.FeedItem;
import app.swapr.feed.dto.FeedPage;
import app.swapr.feed.dto.Location;
import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.dto.RankingProfiles;
import app.swapr.feed.dto.WeightedInterest;
import app.swapr.feed.exception.FieldError;
import java.util.UUID;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeImageHints.class)
class NativeImageHints implements RuntimeHintsRegistrar {

  @Override
  public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
    hints.reflection().registerType(UUID[].class);
    new BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(),
        FieldError.class, FeedPage.class, FeedItem.class, RankingProfiles.class, RankingProfile.class,
        Location.class, WeightedInterest.class, DismissedListingIds.class, CandidateListings.class,
        CandidateListing.class, CategoryNode.class);
  }
}
