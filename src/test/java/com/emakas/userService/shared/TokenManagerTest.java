package com.emakas.userService.shared;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.emakas.userService.model.AccessToken;
import com.emakas.userService.model.Application;
import com.emakas.userService.model.LoginSession;
import com.emakas.userService.model.User;
import com.emakas.userService.model.UserLogin;
import com.emakas.userService.repository.RevokedTokenRepository;
import com.emakas.userService.service.TokenService;
import com.emakas.userService.shared.enums.TokenVerificationStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenManagerTest {
    private static final String ISSUER = "https://issuer.example";
    private static final String AUDIENCE = "users-api";
    private static final String SCOPE = "users:read";

    private static TokenManager tokenManager;
    private static Algorithm signingAlgorithm;
    private static Algorithm otherSigningAlgorithm;

    @BeforeAll
    static void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        RSAPublicKey publicKey = (RSAPublicKey) keys.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keys.getPrivate();
        signingAlgorithm = Algorithm.RSA256(publicKey, privateKey);

        KeyPair otherKeys = generator.generateKeyPair();
        otherSigningAlgorithm = Algorithm.RSA256(
                (RSAPublicKey) otherKeys.getPublic(), (RSAPrivateKey) otherKeys.getPrivate());

        RsaKeyFactory keyFactory = mock(RsaKeyFactory.class);
        when(keyFactory.getPublicKey()).thenReturn(publicKey);
        when(keyFactory.getPrivateKey()).thenReturn(privateKey);
        tokenManager = new TokenManager(ISSUER, "unused-test-secret", 300, 7, 300, keyFactory);
    }

    @Test
    void acceptsValidTokenWithExpectedAudienceAndScope() {
        String token = tokenBuilder().sign(signingAlgorithm);

        assertEquals(TokenVerificationStatus.SUCCESS,
                tokenManager.verifyJwtToken(token, new String[]{AUDIENCE}, new String[]{SCOPE}));
    }

    @Test
    void signsIdTokenForTheLoginClientAndPreservesNonce() {
        User user = new User();
        user.setId(UUID.randomUUID());
        Application client = new Application();
        client.setId(UUID.randomUUID());
        LoginSession session = new LoginSession();
        session.setNonce("client-nonce");
        UserLogin login = new UserLogin();
        login.setLoggedUser(user);
        login.setRequestedClient(client);
        login.setRelatedSession(session);
        String issuer = ISSUER + "/tenant";

        String jwt = tokenManager.serializeIdToken(tokenManager.createIdToken(login, issuer));
        DecodedJWT verified = JWT.require(signingAlgorithm)
                .withIssuer(issuer)
                .withAudience(client.getId().toString())
                .withSubject(user.getId().toString())
                .withClaim("nonce", "client-nonce")
                .withClaimPresence("exp")
                .withClaimPresence("iat")
                .build().verify(jwt);

        assertEquals(Constants.OIDC_SIGNING_KEY_ID, verified.getKeyId());
    }

    @Test
    void rejectsExpiredToken() {
        String token = tokenBuilder().withExpiresAt(Instant.EPOCH).sign(signingAlgorithm);

        assertEquals(TokenVerificationStatus.EXPIRED, tokenManager.verifyJwtToken(token));
    }

    @Test
    void rejectsUnsignedToken() {
        String token = tokenBuilder().sign(Algorithm.none());

        assertEquals(TokenVerificationStatus.INVALID_ALGORITHM, tokenManager.verifyJwtToken(token));
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        String token = tokenBuilder().sign(otherSigningAlgorithm);

        assertEquals(TokenVerificationStatus.INVALID_SIGNATURE, tokenManager.verifyJwtToken(token));
    }

    @Test
    void rejectsUnexpectedIssuer() {
        String token = tokenBuilder().withIssuer("https://other.example").sign(signingAlgorithm);

        assertEquals(TokenVerificationStatus.FAILED, tokenManager.verifyJwtToken(token));
    }

    @Test
    void rejectsMissingRequiredAudience() {
        String token = tokenBuilder().sign(signingAlgorithm);

        assertEquals(TokenVerificationStatus.FAILED,
                tokenManager.verifyJwtToken(token, new String[]{"another-api"}, null));
    }

    @Test
    void rejectsMissingRequiredScope() {
        String token = tokenBuilder().sign(signingAlgorithm);

        assertEquals(TokenVerificationStatus.FAILED,
                tokenManager.verifyJwtToken(token, null, new String[]{SCOPE, "users:write"}));
    }

    @Test
    void revokingRefreshTokenRejectsAccessTokensFromTheSameLogin() {
        RevokedTokenRepository repository = mock(RevokedTokenRepository.class);
        Set<UUID> revoked = new HashSet<>();
        doAnswer(invocation -> {
            revoked.add(invocation.getArgument(0));
            return null;
        }).when(repository).revoke(any(UUID.class));
        when(repository.existsByIdIn(anyCollection()))
                .thenAnswer(invocation -> invocation.<Set<UUID>>getArgument(0).stream().anyMatch(revoked::contains));
        TokenService service = new TokenService(null, tokenManager, null, repository, ISSUER);

        User user = new User();
        user.setId(UUID.randomUUID());
        Application client = new Application();
        client.setId(UUID.randomUUID());
        UserLogin login = new UserLogin();
        login.setId(UUID.randomUUID());

        AccessToken access = tokenManager.createAccessToken(user, client, new String[]{AUDIENCE}, new String[]{SCOPE});
        access.setJti(UUID.randomUUID());
        access.setUserLoginId(login.getId());
        String accessJwt = tokenManager.serializeAccessToken(access);
        var refresh = tokenManager.createRefreshToken(login);
        refresh.setJti(UUID.randomUUID());
        String refreshJwt = tokenManager.serializeRefreshToken(refresh);
        String unrelatedJwt = tokenManager.createCustomToken(Map.of());

        assertEquals(TokenVerificationStatus.SUCCESS, service.verifyToken(accessJwt));
        assertEquals(TokenVerificationStatus.SUCCESS, service.verifyToken(refreshJwt));
        assertThrows(IllegalArgumentException.class, () -> tokenManager.parseRefreshToken(accessJwt));

        service.revokeTokens(refreshJwt);

        assertEquals(TokenVerificationStatus.FAILED, service.verifyToken(accessJwt));
        assertEquals(TokenVerificationStatus.FAILED, service.verifyToken(refreshJwt));
        assertTrue(service.introspect(accessJwt).isEmpty());
        assertEquals(TokenVerificationStatus.SUCCESS, service.verifyToken(unrelatedJwt));
    }

    private static JWTCreator.Builder tokenBuilder() {
        return JWT.create()
                .withIssuer(ISSUER)
                .withAudience(AUDIENCE)
                .withArrayClaim(Constants.JwtClaims.AccessTokenClaims.SCOPE, new String[]{SCOPE})
                .withExpiresAt(Instant.now().plusSeconds(300));
    }
}
