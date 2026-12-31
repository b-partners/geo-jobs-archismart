package app.bpartners.geojobs.endpoint.rest.controller;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.controller.v1.SecurityController;
import app.bpartners.geojobs.endpoint.rest.security.AuthProvider;
import app.bpartners.geojobs.repository.model.community.CommunityAuthorization;
import org.junit.jupiter.api.Test;

class SecurityControllerWhoamiTest {
  private final AuthProvider authProvider = mock(AuthProvider.class);
  private final SecurityController subject =
      new SecurityController(null, authProvider, null, null, null, null, null);

  @Test
  void the_owner_of_the_calling_key_is_identified_with_its_analysis_consumer() {
    var consumerId = randomUUID().toString();
    when(authProvider.getAuthenticatedCommunity())
        .thenReturn(
            CommunityAuthorization.builder().name("name").analysisConsumerId(consumerId).build());

    var actual = subject.whoami();

    assertEquals("name", actual.getName());
    assertEquals(consumerId, actual.getAnalysisConsumerId());
  }
}
