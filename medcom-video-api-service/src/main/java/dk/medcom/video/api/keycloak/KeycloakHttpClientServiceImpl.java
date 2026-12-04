package dk.medcom.video.api.keycloak;

import com.fasterxml.jackson.annotation.JsonProperty;
import dk.medcom.video.api.service.exception.KeycloakClientException;
import jakarta.ws.rs.core.MediaType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class KeycloakHttpClientServiceImpl implements KeycloakHttpClientService {
    private final static Logger logger = LoggerFactory.getLogger(KeycloakHttpClientServiceImpl.class);
    private final static String keycloakTokenPath = "/protocol/openid-connect/token";
    static final Duration EXPIRY_MARGIN = Duration.ofSeconds(30);

    private final String videoApiClient;
    private final String videoApiClientSecret;
    private final RestClient restClient;
    private final Clock clock;

    private volatile CachedToken cachedToken;

    public KeycloakHttpClientServiceImpl(String endpoint, String videoApiClient,
                                         String videoApiClientSecret, RestClient.Builder restClientBuilder) {
        this(endpoint, videoApiClient, videoApiClientSecret, restClientBuilder, Clock.systemUTC());
    }

    KeycloakHttpClientServiceImpl(String endpoint, String videoApiClient,
                                  String videoApiClientSecret, RestClient.Builder restClientBuilder, Clock clock) {
        this.videoApiClient = videoApiClient;
        this.videoApiClientSecret = videoApiClientSecret;
        this.restClient = restClientBuilder.baseUrl(endpoint).build();
        this.clock = clock;
    }

    @Override
    public String getVideoApiAccessToken() {
        var token = cachedToken;
        if (token != null && token.isValid(clock.instant())) {
            return token.accessToken();
        }

        synchronized (this) {
            token = cachedToken;
            if (token != null && token.isValid(clock.instant())) {
                return token.accessToken();
            }

            cachedToken = fetchToken();
            return cachedToken.accessToken();
        }
    }

    private CachedToken fetchToken() {
        logger.debug("Get video api client token from keycloak.");

        var response = restClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path(keycloakTokenPath)
                        .build())
                .header("Content-Type", MediaType.APPLICATION_FORM_URLENCODED)
                .body("grant_type=client_credentials" +
                        "&client_id=" + videoApiClient +
                        "&client_secret=" + videoApiClientSecret)
                .retrieve()
                .body(KeyCloakToken.class);

        if (response == null || response.accessToken() == null) {
            logger.warn("Failed to retrieve video api access token.");
            throw new KeycloakClientException("Failed to retrieve video api access token.");
        }

        var lifetime = response.expiresIn() != null ? Duration.ofSeconds(response.expiresIn()) : Duration.ZERO;
        var refreshAt = clock.instant().plus(lifetime).minus(EXPIRY_MARGIN);

        return new CachedToken(response.accessToken(), refreshAt);
    }

    record KeyCloakToken(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("expires_in") Long expiresIn) {}

    private record CachedToken(String accessToken, Instant refreshAt) {
        boolean isValid(Instant now) {
            return now.isBefore(refreshAt);
        }
    }
}
