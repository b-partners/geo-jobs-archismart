package app.bpartners.geojobs.service.geoserver;

import static java.util.stream.Collectors.toUnmodifiableSet;

import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Signs the URL of our own geoserver right before it is called, so that the token is neither
 * persisted nor exposed by the API. URLs of any other server are returned untouched: they must
 * never receive a token.
 */
@Component
public class GeoServerUrlSigner {
  private final URI geoServerUri;
  private final Set<String> ownHosts;
  private final SecureLinkTokenGenerator tokenGenerator;

  /**
   * @param legacyHosts hosts of our former geoserver. They are still referenced by the jobs created
   *     before its replacement, so they are redirected to the current one.
   */
  public GeoServerUrlSigner(
      @Value("${geoserver.api.url}") String geoServerUrl,
      @Value("${geoserver.legacy-hosts:35.181.83.111,geoserver.bpartners.app}")
          List<String> legacyHosts,
      SecureLinkTokenGenerator tokenGenerator) {
    this.geoServerUri = URI.create(geoServerUrl);
    this.ownHosts =
        Stream.concat(Stream.of(geoServerUri.getHost()), legacyHosts.stream())
            .map(GeoServerUrlSigner::normalize)
            .collect(toUnmodifiableSet());
    this.tokenGenerator = tokenGenerator;
  }

  public String sign(URL url) {
    if (url == null || !ownHosts.contains(normalize(url.getHost()))) {
      return String.valueOf(url);
    }
    var token = tokenGenerator.generate(geoServerUri.getPath());
    return geoServerUri + "?token=" + token.value() + "&expires=" + token.expires();
  }

  private static String normalize(String host) {
    return host.trim().toLowerCase(Locale.ROOT);
  }
}
