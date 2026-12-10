package pvrlabs.experiments.oauth2;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.RateLimitReachedException;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import io.avaje.jex.http.Context;
import io.avaje.jex.http.HttpFilter;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.text.ParseException;
import java.util.Set;

final class AccessTokenFilter implements HttpFilter {
    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    AccessTokenFilter(String issuer, String audience, JWSAlgorithm algorithm, JWKSource<SecurityContext> keys) {
        processor.setJWSTypeVerifier(new DefaultJOSEObjectTypeVerifier<>(
                new JOSEObjectType("at+jwt"), new JOSEObjectType("application/at+jwt")));
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(algorithm, keys));
        var claims = new DefaultJWTClaimsVerifier<SecurityContext>(
                Set.of(audience), new JWTClaimsSet.Builder().issuer(issuer).build(),
                Set.of("exp", "sub", "iat", "jti", "client_id"), Set.of());
        claims.setMaxClockSkew(30);
        processor.setJWTClaimsSetVerifier((tokenClaims, context) -> {
            claims.verify(tokenClaims, context);
            if (tokenClaims.getExpirationTime() == null || tokenClaims.getIssueTime() == null
                    || !nonblankString(tokenClaims.getClaim("sub"))
                    || !nonblankString(tokenClaims.getClaim("jti"))
                    || !nonblankString(tokenClaims.getClaim("client_id"))) {
                throw new BadJWTException("Invalid required access-token claim");
            }
        });
    }

    static JWKSource<SecurityContext> remoteKeys(URI uri, boolean rateLimit) throws IOException {
        var retriever = new DefaultResourceRetriever(2_000, 2_000, 128 * 1024) {
            @Override
            protected HttpURLConnection openHTTPConnection(URL url) throws IOException {
                var connection = super.openHTTPConnection(url);
                connection.setInstanceFollowRedirects(false);
                return connection;
            }
        };
        return JWKSourceBuilder.<SecurityContext>create(uri.toURL(), retriever)
                .cache(300_000, 3_000)
                .refreshAheadCache(false)
                .rateLimited(rateLimit)
                .build();
    }

    @Override
    public void filter(Context ctx, FilterChain chain) {
        if (ctx.path().equals("/public")) {
            chain.proceed();
            return;
        }
        var authorization = ctx.headerValues("Authorization");
        if (authorization == null || authorization.isEmpty()) {
            unauthorized(ctx, "Bearer");
            return;
        }
        String header = authorization.getFirst();
        if (authorization.size() != 1 || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            unauthorized(ctx, "Bearer");
            return;
        }

        try {
            var claims = processor.process(header.substring(7).strip(), null);
            ctx.attribute("oauth2.scope", claims.getStringClaim("scope"));
        } catch (RateLimitReachedException | ParseException | BadJOSEException invalid) {
            unauthorized(ctx, "Bearer error=\"invalid_token\"");
            return;
        } catch (KeySourceException unavailable) {
            ctx.status(503).text("Authentication temporarily unavailable");
            return;
        } catch (JOSEException invalid) {
            unauthorized(ctx, "Bearer error=\"invalid_token\"");
            return;
        }
        chain.proceed();
    }

    private static boolean nonblankString(Object claim) {
        return claim instanceof String value && !value.isBlank();
    }

    private static void unauthorized(Context ctx, String challenge) {
        ctx.header("WWW-Authenticate", challenge);
        ctx.status(401).text("Unauthorized");
    }
}
