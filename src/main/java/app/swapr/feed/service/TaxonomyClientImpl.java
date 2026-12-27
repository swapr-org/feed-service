package app.swapr.feed.service;

import app.swapr.feed.dto.CategoryNode;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class TaxonomyClientImpl implements TaxonomyClient {

  private final RestClient restClient;
  private volatile Map<UUID, List<UUID>> cached = Map.of();

  TaxonomyClientImpl(RestClient userServiceClient) {
    this.restClient = userServiceClient;
  }

  @Override
  public Map<UUID, List<UUID>> paths(String bearerToken, Set<UUID> categoryIds)
      throws UpstreamUnavailableException {
    Map<UUID, List<UUID>> known = cached;
    if (known.keySet().containsAll(categoryIds)) {
      return known;
    }
    Map<UUID, List<UUID>> fresh = fetch(bearerToken);
    cached = fresh;
    return fresh;
  }

  private Map<UUID, List<UUID>> fetch(String bearerToken) throws UpstreamUnavailableException {
    try {
      List<CategoryNode> tree = restClient.get()
          .uri("/v1/taxonomy")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
          .retrieve()
          .body(new ParameterizedTypeReference<List<CategoryNode>>() { });
      if (tree == null) {
        throw new UpstreamUnavailableException();
      }
      Map<UUID, List<UUID>> paths = new HashMap<>();
      collect(tree, List.of(), paths);
      return Map.copyOf(paths);
    } catch (RestClientException | IllegalArgumentException e) {
      throw new UpstreamUnavailableException();
    }
  }

  private static void collect(List<CategoryNode> nodes, List<UUID> parent, Map<UUID, List<UUID>> paths) {
    for (CategoryNode node : nodes) {
      List<UUID> path = new ArrayList<>(parent);
      path.add(node.id());
      paths.put(node.id(), List.copyOf(path));
      if (node.children() != null) {
        collect(node.children(), path, paths);
      }
    }
  }
}
