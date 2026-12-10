package pvrlabs.experiments.oauth2;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import io.avaje.jex.Jex;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static pvrlabs.experiments.oauth2.LocalIssuer.*;

class ResourceApplicationTest {
    private static RSAKey trusted;
    private static RSAKey rotated;
    private static RSAKey impersonator;
    private LocalIssuer issuer;
    private HttpClient client;
    private Jex.Server app;

    @BeforeAll
    static void keys() throws Exception {
        trusted = key("first");
        rotated = key("next");
        impersonator = key("first");
    }

    @BeforeEach
    void startIssuer() throws Exception {
        issuer = new LocalIssuer(0, trusted);
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void stop() {
        if (app != null) app.shutdown();
        client.close();
        issuer.close();
    }

    @Test
    void verifiesTokensAndKeepsAuthenticationSeparateFromScope() throws Exception {
        start("/jwks");
        expect("/public", null, 200, "public", null);
        expect("/protected", null, 401, "Unauthorized", "Bearer");
        expect("/protected", "invalid", 401, "Unauthorized", "Bearer error=\"invalid_token\"");
        assertEquals(0, issuer.fetches.get());
        String valid = token(trusted, header(), claims().audience(List.of("another", AUDIENCE)));
        expect("/protected", valid, 200, "authenticated", null);
        expect("/reports", valid, 200, "reports", null);
        expect("/reports", token(trusted, header(), claims().claim("scope", "reports:read-all read")),
                403, "Forbidden", "Bearer error=\"insufficient_scope\", scope=\"reports:read\"");
        expect("/reports", token(trusted, header(), claims().claim("scope", null)),
                403, "Forbidden", "Bearer error=\"insufficient_scope\", scope=\"reports:read\"");
        assertEquals(1, issuer.fetches.get());
    }

    @Test
    void enforcesClaimAndAlgorithmPolicyWithoutLeakingCredentials() throws Exception {
        start("/jwks");
        var root = Logger.getLogger("");
        var logs = new java.util.concurrent.ConcurrentLinkedQueue<LogRecord>();
        var capture = new Handler() {
            @Override public void publish(LogRecord record) { logs.add(record); }
            @Override public void flush() {}
            @Override public void close() {}
        };
        root.addHandler(capture);
        var now = Instant.now();
        try {
            for (String rejected : List.of(
                    token(impersonator, header(), claims()),
                    token(trusted, header(), claims().issuer("https://other-issuer.example")),
                    token(trusted, header(), claims().audience("https://other-api.example")),
                    token(trusted, header(), claims().expirationTime(null)),
                    token(trusted, header(), claims().expirationTime(null).serializeNullClaims(true)),
                    token(trusted, header(), claims().claim("exp", "not-a-date")),
                    token(trusted, header(), claims().expirationTime(Date.from(now.minusSeconds(120)))),
                    token(trusted, header(), claims().notBeforeTime(Date.from(now.plusSeconds(120)))),
                    token(trusted, header().type(JOSEObjectType.JWT), claims()),
                    token(trusted, new JWSHeader.Builder(JWSAlgorithm.RS512).type(TOKEN_TYPE), claims()))) {
                expect("/protected", rejected, 401, "Unauthorized", "Bearer error=\"invalid_token\"");
                assertTrue(logs.stream().noneMatch(record -> record.getMessage().contains(rejected)));
            }
            assertTrue(logs.stream().noneMatch(record -> record.getThrown() != null),
                    "Authentication failures must not log exception details");
        } finally {
            root.removeHandler(capture);
        }
        expect("/protected", token(trusted, header(), claims()
                .expirationTime(Date.from(now.minusSeconds(5))).notBeforeTime(Date.from(now.plusSeconds(5)))),
                200, "authenticated", null);
    }

    @Test
    void rejectsNullWrongTypeAndBlankRequiredClaims() throws Exception {
        start("/jwks");
        for (String name : List.of("iss", "aud", "exp", "iat", "sub", "jti", "client_id")) {
            expectInvalidClaim(name, null);
            expectInvalidClaim(name, true);
        }
        for (String name : List.of("sub", "jti", "client_id")) {
            expectInvalidClaim(name, "  ");
        }
    }

    private void expectInvalidClaim(String name, Object value) throws Exception {
        String jwt = token(trusted, header(), claims().claim(name, value).serializeNullClaims(true));
        expect("/protected", jwt, 401, "Unauthorized", "Bearer error=\"invalid_token\"");
    }

    @Test
    void refreshesOnNewKeyAndIgnoresTokenProvidedKeyUrls() throws Exception {
        start("/jwks");
        expect("/protected", token(trusted, header(), claims()), 200, "authenticated", null);
        issuer.publishedKeys = new JWKSet(rotated.toPublicJWK());
        expect("/protected", token(rotated, header(), claims()), 200, "authenticated", null);
        assertEquals(2, issuer.fetches.get());
        expect("/protected", token(trusted, header().jwkURL(issuer.uri("/redirect")), claims()),
                401, "Unauthorized", "Bearer error=\"invalid_token\"");
        assertEquals(3, issuer.fetches.get());
    }

    @Test
    void rateLimitsUnknownKeyRefreshesAndKeepsCachedKeysUsable() throws Exception {
        var filter = new AccessTokenFilter(ISSUER, AUDIENCE, JWSAlgorithm.RS256,
                AccessTokenFilter.remoteKeys(issuer.uri("/jwks"), true));
        app = new ResourceApplication(filter).start(0);
        String known = token(trusted, header(), claims());
        expect("/protected", known, 200, "authenticated", null);
        String unknown = token(rotated, header(), claims());
        for (int attempt = 0; attempt < 3; attempt++) {
            expect("/protected", unknown, 401, "Unauthorized", "Bearer error=\"invalid_token\"");
        }
        expect("/protected", known, 200, "authenticated", null);
        assertEquals(2, issuer.fetches.get());
    }

    @Test
    void distinguishesColdOutageFromCachedValidation() throws Exception {
        issuer.unavailable = true;
        start("/jwks");
        String valid = token(trusted, header(), claims());
        expect("/protected", valid, 503, "Authentication temporarily unavailable", null);
        issuer.unavailable = false;
        expect("/protected", valid, 200, "authenticated", null);
        issuer.unavailable = true;
        expect("/protected", valid, 200, "authenticated", null);
        expect("/protected", token(rotated, header(), claims()),
                503, "Authentication temporarily unavailable", null);
        assertEquals(3, issuer.fetches.get());
    }

    @Test
    void doesNotFollowJwksRedirects() throws Exception {
        start("/redirect");
        expect("/protected", token(trusted, header(), claims()),
                503, "Authentication temporarily unavailable", null);
        assertEquals(0, issuer.fetches.get());
    }

    private void start(String jwksPath) throws Exception {
        // Disable the refresh limiter here to exercise rotation and outage/recovery without sleeps.
        var filter = new AccessTokenFilter(ISSUER, AUDIENCE, JWSAlgorithm.RS256,
                AccessTokenFilter.remoteKeys(issuer.uri(jwksPath), false));
        app = new ResourceApplication(filter).start(0);
    }

    private void expect(String path, String token, int status, String body, String challenge) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.port() + path))
                .timeout(Duration.ofSeconds(5));
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(body, response.body());
        assertEquals(challenge, response.headers().firstValue("WWW-Authenticate").orElse(null));
    }
}
