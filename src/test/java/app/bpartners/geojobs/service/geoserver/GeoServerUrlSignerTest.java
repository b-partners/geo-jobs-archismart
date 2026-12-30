package app.bpartners.geojobs.service.geoserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GeoServerUrlSignerTest {
  private static final String GEOSERVER_URL = "https://geoserver.birdia.fr/geoserver/cite/wms";
  private static final long TTL_SECONDS = 3600;

  SecureLinkTokenGenerator tokenGenerator = new SecureLinkTokenGenerator("secretMock", TTL_SECONDS);
  GeoServerUrlSigner subject =
      new GeoServerUrlSigner(
          GEOSERVER_URL, List.of("35.181.83.111", "geoserver.bpartners.app"), tokenGenerator);

  @Test
  void token_is_the_one_expected_by_nginx() {
    var actual =
        tokenGenerator.generate("/geoserver/cite/wms", Instant.ofEpochSecond(1_800_000_000L));

    // printf '%s' '1800003600/geoserver/cite/wms secretMock' | openssl md5 -binary
    //   | openssl base64 | tr +/ -_ | tr -d =
    assertEquals("rL-rn-il5KauvYZI1aHgkg", actual.value());
    assertEquals(1_800_003_600L, actual.expires());
  }

  @Test
  void blank_secret_is_rejected() {
    assertThrows(
        IllegalArgumentException.class, () -> new SecureLinkTokenGenerator(" ", TTL_SECONDS));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        GEOSERVER_URL,
        "https://GEOSERVER.birdia.fr/geoserver/cite/wms?token=old&expires=1",
        "http://35.181.83.111/geoserver/cite/wms",
        "https://geoserver.bpartners.app/geoserver/cite/wms"
      })
  void own_geoserver_urls_target_the_current_one_with_a_token(String url) throws Exception {
    var before = Instant.now().getEpochSecond();

    var actual = subject.sign(new URL(url));

    var matcher =
        Pattern.compile("\\Q" + GEOSERVER_URL + "\\E\\?token=[A-Za-z0-9_-]{22}&expires=(\\d+)")
            .matcher(actual);
    assertTrue(matcher.matches(), actual);
    var expires = Long.parseLong(matcher.group(1));
    assertTrue(expires >= before + TTL_SECONDS);
    assertTrue(expires <= Instant.now().getEpochSecond() + TTL_SECONDS);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://data.grandlyon.com/fr/geoserv/grandlyon/ows",
        "https://geoserver.birdia.fr.evil.com/geoserver/cite/wms",
        "https://geoserver.birdia.fr@evil.com/geoserver/cite/wms"
      })
  void other_servers_never_receive_a_token(String url) throws Exception {
    assertEquals(url, subject.sign(new URL(url)));
  }
}
