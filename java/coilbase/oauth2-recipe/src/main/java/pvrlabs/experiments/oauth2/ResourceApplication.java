package pvrlabs.experiments.oauth2;

import com.nimbusds.jose.JWSAlgorithm;
import io.avaje.jex.Jex;
import io.avaje.jex.http.HttpFilter;
import pvrlabs.coilbase.jex.CoilBaseJexApplication;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

public final class ResourceApplication extends CoilBaseJexApplication {
    private final HttpFilter authentication;

    ResourceApplication(HttpFilter authentication) {
        this.authentication = authentication;
    }

    @Override
    protected void registerRoutes(Jex jex) {
        jex.config(config -> config.host("127.0.0.1"));
        jex.filter(authentication);
        jex.get("/public", ctx -> ctx.text("public"));
        jex.get("/protected", ctx -> ctx.text("authenticated"));
        jex.get("/reports", ctx -> {
            String scope = ctx.attribute("oauth2.scope");
            if (scope == null || !Arrays.asList(scope.split(" ")).contains("reports:read")) {
                ctx.header("WWW-Authenticate", "Bearer error=\"insufficient_scope\", scope=\"reports:read\"");
                ctx.status(403).text("Forbidden");
                return;
            }
            ctx.text("reports");
        });
    }

    public static void main(String[] args) throws Exception {
        run(authenticationFromEnvironment());
    }

    static HttpFilter authenticationFromEnvironment() throws Exception {
        String issuer = required("OAUTH2_ISSUER");
        String audience = required("OAUTH2_AUDIENCE");
        String algorithm = System.getenv().getOrDefault("OAUTH2_JWS_ALGORITHM", "RS256");
        if (!Set.of("RS256", "RS384", "RS512").contains(algorithm)) {
            throw new IllegalArgumentException("OAUTH2_JWS_ALGORITHM must be RS256, RS384 or RS512");
        }
        URI jwks = URI.create(required("OAUTH2_JWKS_URL"));
        if (jwks.getHost() == null || jwks.getUserInfo() != null || jwks.getFragment() != null
                || !("https".equalsIgnoreCase(jwks.getScheme())
                || ("http".equalsIgnoreCase(jwks.getScheme()) && "127.0.0.1".equals(jwks.getHost())))) {
            throw new IllegalArgumentException("OAUTH2_JWKS_URL must use HTTPS or HTTP on 127.0.0.1");
        }
        return new AccessTokenFilter(issuer, audience, JWSAlgorithm.parse(algorithm),
                AccessTokenFilter.remoteKeys(jwks, true));
    }

    static void run(HttpFilter authentication) throws InterruptedException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        var stopped = new CountDownLatch(1);
        var server = new ResourceApplication(authentication).start(port);
        server.onShutdown(stopped::countDown);
        System.out.println("Listening on http://127.0.0.1:" + server.port());
        try {
            stopped.await();
        } catch (InterruptedException interrupted) {
            server.shutdown();
            throw interrupted;
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Set " + name + " before starting the application");
        }
        return value;
    }
}
