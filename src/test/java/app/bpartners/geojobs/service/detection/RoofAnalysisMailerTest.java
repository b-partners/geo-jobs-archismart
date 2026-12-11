package app.bpartners.geojobs.service.detection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.model.Prospect;
import app.bpartners.geojobs.endpoint.rest.security.AuthProvider;
import app.bpartners.geojobs.mail.Email;
import app.bpartners.geojobs.mail.Mailer;
import app.bpartners.geojobs.repository.model.community.CommunityAuthorization;
import app.bpartners.geojobs.service.EmailRecipientResolver;
import app.bpartners.geojobs.template.HTMLTemplateParser;
import jakarta.mail.internet.InternetAddress;
import java.io.File;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;

class RoofAnalysisMailerTest {
  private static final String COMMUNITY_EMAIL = "community@example.com";

  HTMLTemplateParser htmlTemplateParserMock = mock();
  Mailer mailerMock = mock();
  AuthProvider authProviderMock = mock();
  EmailRecipientResolver emailRecipientResolverMock = mock();
  RoofAnalysisMailer subject =
      new RoofAnalysisMailer(
          htmlTemplateParserMock, mailerMock, authProviderMock, emailRecipientResolverMock);
  File pdf = new File("analysis.pdf");

  Prospect prospect =
      new Prospect()
          .firstName("Jane")
          .lastName("Doe")
          .phone("0102030405")
          .email("jane@example.com")
          .address("1 rue de Paris");

  @BeforeEach
  void setUp() throws Exception {
    var community = CommunityAuthorization.builder().email(COMMUNITY_EMAIL).build();
    when(authProviderMock.getAuthenticatedCommunity()).thenReturn(community);
    when(emailRecipientResolverMock.resolve(community, COMMUNITY_EMAIL))
        .thenReturn(COMMUNITY_EMAIL);
    when(emailRecipientResolverMock.adminCopyUnless(COMMUNITY_EMAIL))
        .thenReturn(List.of(new InternetAddress("admin@example.com")));
    when(htmlTemplateParserMock.apply(eq("roofer_detection_made"), any(Context.class)))
        .thenReturn("<html>analysis</html>");
  }

  private Email sentEmail() {
    var captor = ArgumentCaptor.forClass(Email.class);
    verify(mailerMock).accept(captor.capture());
    return captor.getValue();
  }

  @Test
  void accept_sends_the_analysis_to_the_community_with_admin_copy_and_pdf() {
    ReflectionTestUtils.setField(subject, "env", "prod");

    subject.accept(prospect, pdf);

    var email = sentEmail();
    assertEquals(COMMUNITY_EMAIL, email.to().getAddress());
    assertEquals("admin@example.com", email.cc().getFirst().getAddress());
    assertTrue(email.bcc().isEmpty());
    assertEquals("<html>analysis</html>", email.htmlBody());
    assertEquals(List.of(pdf), email.attachments());
    assertEquals("Analyse de la toiture de l’adresse 1 rue de Paris", email.subject());
  }

  @Test
  void accept_prefixes_the_subject_with_the_environment_outside_prod() {
    ReflectionTestUtils.setField(subject, "env", "dev");

    subject.accept(prospect, pdf);

    assertEquals("[dev] Analyse de la toiture de l’adresse 1 rue de Paris", sentEmail().subject());
  }

  @Test
  void accept_gives_the_prospect_details_to_the_email_template() {
    ReflectionTestUtils.setField(subject, "env", "prod");

    subject.accept(prospect, pdf);

    var contextCaptor = ArgumentCaptor.forClass(Context.class);
    verify(htmlTemplateParserMock).apply(eq("roofer_detection_made"), contextCaptor.capture());
    var context = contextCaptor.getValue();
    assertEquals("Jane", context.getVariable("firstName"));
    assertEquals("Doe", context.getVariable("lastName"));
    assertEquals("0102030405", context.getVariable("phoneNumber"));
    assertEquals("jane@example.com", context.getVariable("email"));
    assertEquals("1 rue de Paris", context.getVariable("address"));
    assertTrue(
        context
            .getVariable("creationDatetime")
            .toString()
            .matches("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}"));
  }
}
