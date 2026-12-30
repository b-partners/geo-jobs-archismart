package app.bpartners.geojobs.endpoint.rest.security.authenticator;

import static app.bpartners.geojobs.endpoint.rest.security.authenticator.ApiKeyAuthenticator.API_KEY_HEADER;
import static app.bpartners.geojobs.endpoint.rest.security.model.Authority.Role.ROLE_ADMIN;
import static app.bpartners.geojobs.endpoint.rest.security.model.Authority.Role.ROLE_COMMUNITY;
import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.security.authorizer.CommunityUserSubscriptionAuthorizer;
import app.bpartners.geojobs.repository.CommunityAuthorizationRepository;
import app.bpartners.geojobs.repository.model.community.CommunityAuthorization;
import app.bpartners.geojobs.repository.model.community.RevokedApiKey;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

class ApiKeyAuthenticatorTest {
  private static final String KEY = "key";
  private static final String OTHER_KEY = "other-key";

  private final CommunityAuthorizationRepository repository =
      mock(CommunityAuthorizationRepository.class);
  private final ApiKeyAuthenticator subject =
      new ApiKeyAuthenticator(repository, mock(CommunityUserSubscriptionAuthorizer.class));

  private CommunityAuthorization community(List<RevokedApiKey> revokedApiKeys) {
    return CommunityAuthorization.builder()
        .id("community_id")
        .role(ROLE_COMMUNITY)
        .revokedApiKeys(revokedApiKeys)
        .build();
  }

  private void authenticate(String apiKey) {
    subject.retrieveUser(
        API_KEY_HEADER, new UsernamePasswordAuthenticationToken(API_KEY_HEADER, apiKey));
  }

  @Test
  void active_key_is_accepted() {
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(community(List.of())));

    assertDoesNotThrow(() -> authenticate(KEY));
  }

  @Test
  void revoked_key_is_refused() {
    var revoked = RevokedApiKey.builder().revokedApiKeyValue(KEY).build();
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(community(List.of(revoked))));

    var exception = assertThrows(BadCredentialsException.class, () -> authenticate(KEY));

    assertEquals("Bad credentials: api key revoked", exception.getMessage());
  }

  @Test
  void missing_key_is_refused() {
    var exception = assertThrows(BadCredentialsException.class, () -> authenticate(null));

    assertEquals("Bad credentials: api key missing", exception.getMessage());
  }

  @Test
  void blank_key_is_refused() {
    var exception = assertThrows(BadCredentialsException.class, () -> authenticate(" "));

    assertEquals("Bad credentials: api key missing", exception.getMessage());
  }

  @Test
  void unknown_key_is_refused() {
    var unknownKey = randomUUID().toString();
    when(repository.findByApiKey(unknownKey)).thenReturn(Optional.empty());

    var exception = assertThrows(BadCredentialsException.class, () -> authenticate(unknownKey));

    assertEquals("Bad credentials: api key unknown", exception.getMessage());
  }

  @Test
  void key_of_a_community_with_revoked_access_is_refused() {
    var apiKey = randomUUID().toString();
    var community =
        CommunityAuthorization.builder()
            .id(randomUUID().toString())
            .role(ROLE_COMMUNITY)
            .isApiKeyRevoked(true)
            .build();
    when(repository.findByApiKey(apiKey)).thenReturn(Optional.of(community));

    var exception = assertThrows(BadCredentialsException.class, () -> authenticate(apiKey));

    assertEquals("Bad credentials: access revoked", exception.getMessage());
  }

  @Test
  void other_key_of_the_same_community_stays_valid_when_one_is_revoked() {
    var revoked = RevokedApiKey.builder().revokedApiKeyValue(OTHER_KEY).build();
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(community(List.of(revoked))));

    assertDoesNotThrow(() -> authenticate(KEY));
  }

  private CommunityAuthorization admin() {
    return CommunityAuthorization.builder()
        .id("service")
        .role(ROLE_ADMIN)
        .revokedApiKeys(List.of())
        .build();
  }

  private CommunityAuthorization consumerCommunity() {
    return CommunityAuthorization.builder()
        .id("consumer-community")
        .apiKey("consumer-key")
        .role(ROLE_COMMUNITY)
        .revokedApiKeys(List.of())
        .build();
  }

  private UserDetails authenticateOnBehalfOf(String apiKey, String consumerId) {
    var token = new UsernamePasswordAuthenticationToken(API_KEY_HEADER, apiKey);
    token.setDetails(consumerId);
    return subject.retrieveUser(API_KEY_HEADER, token);
  }

  @Test
  void service_key_acts_as_the_community_of_the_consumer_it_names() {
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(admin()));
    when(repository.findByAnalysisConsumerId("consumer"))
        .thenReturn(Optional.of(consumerCommunity()));

    var actual = authenticateOnBehalfOf(KEY, "consumer");

    assertEquals("consumer-key", actual.getPassword());
    assertEquals(
        List.of(ROLE_COMMUNITY.name()),
        actual.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
  }

  @Test
  void service_key_stays_itself_when_the_consumer_has_no_community() {
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(admin()));
    when(repository.findByAnalysisConsumerId("consumer")).thenReturn(Optional.empty());

    assertEquals(KEY, authenticateOnBehalfOf(KEY, "consumer").getPassword());
  }

  @Test
  void service_key_stays_itself_when_the_community_of_the_consumer_is_revoked() {
    var revoked = consumerCommunity();
    revoked.setApiKeyRevoked(true);
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(admin()));
    when(repository.findByAnalysisConsumerId("consumer")).thenReturn(Optional.of(revoked));

    assertEquals(KEY, authenticateOnBehalfOf(KEY, "consumer").getPassword());
  }

  @Test
  void a_key_that_is_not_admin_cannot_act_as_another_community() {
    when(repository.findByApiKey(KEY)).thenReturn(Optional.of(community(List.of())));

    var actual = authenticateOnBehalfOf(KEY, "consumer");

    assertEquals(KEY, actual.getPassword());
    verify(repository, never()).findByAnalysisConsumerId(any());
  }
}
