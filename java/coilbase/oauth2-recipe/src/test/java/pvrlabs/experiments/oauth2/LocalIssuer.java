package pvrlabs.experiments.oauth2;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Loopback JWKS and signed test tokens. The private key exists only in this fixture process. */
public final class LocalIssuer implements AutoCloseable {
    static final String ISSUER = "https://test-issuer.example";
    static final String AUDIENCE = "https://reports.example";
    static final JOSEObjectType TOKEN_TYPE = new JOSEObjectType("at+jwt");

    private final HttpServer server;
    final AtomicInteger fetches = new AtomicInteger();
    volatile JWKSet publishedKeys;
    volatile boolean unavailable;

    LocalIssuer(int port, RSAKey key) throws Exception {
        publishedKeys = new JWKSet(key.toPublicJWK());
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/jwks", exchange -> {
            fetches.incrementAndGet();
            try (exchange) {
                if (unavailable) {
                    exchange.sendResponseHeaders(503, -1);
                    return;
                }
                byte[] json = publishedKeys.toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, json.length);
                exchange.getResponseBody().write(json);
            }
        });
        server.createContext("/redirect", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Location", "/jwks");
                exchange.sendResponseHeaders(302, -1);
            }
        });
        server.start();
    }

    URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    static RSAKey key(String id) throws Exception {
        return new RSAKeyGenerator(2048).keyID(id).generate();
    }

    static JWTClaimsSet.Builder claims() {
        var now = Instant.now();
        return new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject("test-user")
                .issueTime(Date.from(now.minusSeconds(300))).expirationTime(Date.from(now.plusSeconds(900)))
                .jwtID("test-token").claim("client_id", "test-client").claim("scope", "reports:read");
    }

    static String token(RSAKey key, JWSHeader.Builder header, JWTClaimsSet.Builder claims) throws Exception {
        var jwt = new SignedJWT(header.keyID(key.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    static JWSHeader.Builder header() {
        return new JWSHeader.Builder(JWSAlgorithm.RS256).type(TOKEN_TYPE);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: LocalIssuer <port> <token-file>");
        }
        var key = key("demo-key");
        try (var issuer = new LocalIssuer(Integer.parseInt(args[0]), key)) {
            Files.writeString(Path.of(args[1]), token(key, header(), claims()));
            System.out.println("Fixture JWKS at " + issuer.uri("/jwks"));
            new CountDownLatch(1).await();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
