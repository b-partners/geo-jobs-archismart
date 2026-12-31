package app.bpartners.geojobs.endpoint.rest.security.authenticator;

import app.bpartners.geojobs.endpoint.rest.security.authorizer.CommunityUserSubscriptionAuthorizer;
import app.bpartners.geojobs.endpoint.rest.security.model.Authority;
import app.bpartners.geojobs.endpoint.rest.security.model.Authority.Role;
import app.bpartners.geojobs.endpoint.rest.security.model.Principal;
import app.bpartners.geojobs.repository.CommunityAuthorizationRepository;
import app.bpartners.geojobs.repository.model.community.CommunityAuthorization;
import java.util.HashSet;
import java.util.Objects;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

@Component
public class ApiKeyAuthenticator implements UsernamePasswordAuthenticator {
  public static final String API_KEY_HEADER = "x-api-key";
  public static final String CONSUMER_ID_HEADER = "x-consumer-id";
  private final CommunityAuthorizationRepository caRepository;
  private final CommunityUserSubscriptionAuthorizer communityUserSubscriptionAuthorizer;

  public ApiKeyAuthenticator(
      CommunityAuthorizationRepository communityAuthorizationRepository,
      CommunityUserSubscriptionAuthorizer communityUserSubscriptionAuthorizer) {
    this.caRepository = communityAuthorizationRepository;
    this.communityUserSubscriptionAuthorizer = communityUserSubscriptionAuthorizer;
  }

  @Override
  public UserDetails retrieveUser(
      String username, UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken) {
    String candidateApiKey = getApiKeyFromHeader(usernamePasswordAuthenticationToken);
    var consumerId = usernamePasswordAuthenticationToken.getDetails();
    var caller = authenticate(candidateApiKey);
    var owner = ownerOf(caller, consumerId instanceof String id ? id : null);
    if (owner == caller) {
      return new Principal(candidateApiKey, authoritiesOf(caller));
    }
    return new Principal(owner.getApiKey(), authoritiesOf(owner));
  }

  /**
   * An admin caller, the service key of analysis, acts as the community of the analysis consumer it
   * names when this one has its own community. Any other caller stays itself.
   */
  private CommunityAuthorization ownerOf(CommunityAuthorization caller, String consumerId) {
    if (consumerId == null || consumerId.isBlank() || !Role.ROLE_ADMIN.equals(caller.getRole())) {
      return caller;
    }
    return caRepository
        .findByAnalysisConsumerId(consumerId)
        .filter(owner -> !owner.isApiKeyRevoked() && owner.getApiKey() != null)
        .orElse(caller);
  }

  private HashSet<Authority> authoritiesOf(CommunityAuthorization authorization) {
    var authorities = new HashSet<Authority>();
    authorities.add(new Authority(authorization.getRole()));
    return authorities;
  }

  private CommunityAuthorization authenticate(String candidateApiKey) {
    if (candidateApiKey == null || candidateApiKey.isBlank()) {
      throw new BadCredentialsException("Bad credentials: api key missing");
    }
    var authorization =
        caRepository
            .findByApiKey(candidateApiKey)
            .orElseThrow(() -> new BadCredentialsException("Bad credentials: api key unknown"));
    if (authorization.isApiKeyRevoked()) {
      throw new BadCredentialsException("Bad credentials: access revoked");
    }
    if (isRevoked(authorization, candidateApiKey)) {
      throw new BadCredentialsException("Bad credentials: api key revoked");
    }
    // communityUserSubscriptionAuthorizer.accept(authenticatedCommunity); TODO: uncomment
    return authorization;
  }

  private static boolean isRevoked(CommunityAuthorization authorization, String apiKey) {
    var revokedApiKeys = authorization.getRevokedApiKeys();
    return revokedApiKeys != null
        && revokedApiKeys.stream()
            .anyMatch(revoked -> apiKey.equals(revoked.getRevokedApiKeyValue()));
  }

  private String getApiKeyFromHeader(
      UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken) {
    Object tokenObject = usernamePasswordAuthenticationToken.getCredentials();
    if (!(tokenObject instanceof String)
        || !Objects.equals(usernamePasswordAuthenticationToken.getName(), API_KEY_HEADER)) {
      return null;
    }
    return ((String) tokenObject);
  }
}
