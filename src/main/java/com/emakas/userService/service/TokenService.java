package com.emakas.userService.service;

import com.emakas.userService.domain.auth.UserPrincipal;
import com.emakas.userService.dto.TokenIntrospectionDto;
import com.emakas.userService.mappers.TokenIntrospectionMapper;
import com.emakas.userService.model.*;
import com.emakas.userService.repository.RevokedTokenRepository;
import com.emakas.userService.repository.UserTokenRepository;
import com.emakas.userService.shared.Constants;
import com.emakas.userService.shared.RequestUtils;
import com.emakas.userService.shared.TokenManager;
import com.emakas.userService.shared.enums.TokenVerificationStatus;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class TokenService {
    private final UserTokenRepository userTokenRepository;
    private final TokenManager tokenManager;
    private final RevokedTokenRepository revokedTokens;
    private final TokenIntrospectionMapper tokenIntrospectionMapper;
    private final Logger logger = LoggerFactory.getLogger(TokenService.class);
    private final String appDomainName;

    @Autowired
    public TokenService(UserTokenRepository repository, TokenManager tokenManager,
            TokenIntrospectionMapper tokenIntrospectionMapper, RevokedTokenRepository revokedTokens, @Value("${app.domain}") String appDomainName) {
        this.userTokenRepository = repository;
        this.tokenManager = tokenManager;
        this.revokedTokens = revokedTokens;
        this.tokenIntrospectionMapper = tokenIntrospectionMapper;
        this.appDomainName = appDomainName;
    }

    @CachePut(value = "tokens", key = "#result.jti")
    public Token save(Token token) {
        return userTokenRepository.save(token);
    }

    @Cacheable(value = "tokens", key = "#jti", unless = "#result.isEmpty()")
    public Optional<Token> getByJti(UUID jti) {
        return userTokenRepository.findById(jti);
    }

    @Transactional
    public void revokeTokens(String... tokens) {
        Set<UUID> ids = new TreeSet<>();
        for (String token : tokens) {
            if (token != null && tokenManager.verifyJwtToken(token) == TokenVerificationStatus.SUCCESS) {
                ids.addAll(revocationIds(token));
            }
        }
        ids.forEach(revokedTokens::revoke);
    }

    public boolean isLoginRevoked(UUID loginId) {
        return revokedTokens.existsById(loginId);
    }

    private Set<UUID> revocationIds(String token) {
        Set<UUID> ids = new HashSet<>();
        tokenManager.getTokenClaim(token, "jti", String.class).map(UUID::fromString).ifPresent(ids::add);
        tokenManager.getTokenClaim(token, Constants.JwtClaims.RefreshTokenClaims.USER_LOGIN, String.class)
                .map(UUID::fromString).ifPresent(ids::add);
        return ids;
    }

    public Optional<TokenIntrospectionDto> introspect(String token) {
        if (verifyToken(token) != TokenVerificationStatus.SUCCESS)
            return Optional.empty();
        return parseTokenAsAccessToken(token).map(accessToken -> {
            TokenIntrospectionDto introspectionDtoValue = tokenIntrospectionMapper.toIntrospection(accessToken);
            introspectionDtoValue.setActive(true);
            return introspectionDtoValue;
        });
    }

    public AccessToken createUserAccessToken(UserLogin userLogin, String[] audiences, String[] scopes) {
        AccessToken token = tokenManager.createAccessToken(userLogin.getLoggedUser(), userLogin.getRequestedClient(),
                audiences, scopes);
        AccessToken savedToken = userTokenRepository.save(token);
        savedToken.setUserLoginId(userLogin.getId());
        return savedToken;
    }

    public RefreshToken createUserRefreshToken(UserLogin userLogin) {
        RefreshToken token = tokenManager.createRefreshToken(userLogin);
        return userTokenRepository.save(token);
    }

    public AccessToken createApplicationAccessToken(Application application, String[] audiences, String[] scopes) {
        return tokenManager.createAccessToken(application, audiences, scopes);
    }

    public RefreshToken createApplicationRefreshToken(Application application) {
        // TODO: Implement creating refresh token for app
        return new RefreshToken();
    }

    public IdToken createIdToken(UserLogin userLogin, String oidcIssuer) {
        return tokenManager.createIdToken(userLogin, oidcIssuer);
    }

    // TODO: You may find persisted solution for db. Or I don't know
    public String createSignInToken(UserPrincipal userPrincipal, HttpServletRequest request) {
        Map<String, String> customClaims = new TreeMap<>();
        customClaims.put("sub", userPrincipal.getUserId().toString());
        if (userPrincipal.getEmail() != null) {
            customClaims.put("email", userPrincipal.getEmail());
        }
        customClaims.put("user_name", userPrincipal.getUsername());
        customClaims.put("session_fingerprint", RequestUtils.getRequestFingerPrint(request));
        return tokenManager.createCustomToken(customClaims);
    }

    public Optional<String> getSessionFingerprintFromToken(String token) {
        return tokenManager.getTokenClaim(token, "session_fingerprint", String.class);
    }

    public Optional<String> getSubjectFromToken(String token) {
        return tokenManager.getTokenClaim(token, "sub", String.class);
    }

    public Optional<String> getUsernameFromToken(String token) {
        return tokenManager.getTokenClaim(token, "user_name", String.class);
    }

    public Optional<String> getEmailFromToken(String token) {
        return tokenManager.getTokenClaim(token, "email", String.class);
    }

    public Optional<Set<String>> getScopesFromToken(String token) {
        return tokenManager.getTokenClaimAsList(token, "scope", String.class).map(HashSet::new);
    }

    public TokenVerificationStatus verifyToken(String token) {
        TokenVerificationStatus status = tokenManager.verifyJwtToken(token);
        if (status != TokenVerificationStatus.SUCCESS)
            return status;
        Set<UUID> ids = revocationIds(token);
        return !ids.isEmpty() && revokedTokens.existsByIdIn(ids) ? TokenVerificationStatus.FAILED : status;
    }

    public Optional<AccessToken> parseTokenAsAccessToken(String token) {
        try {
            return Optional.of(tokenManager.parseAccessToken(token));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    public Optional<RefreshToken> parseTokenAsRefreshToken(String token) {
        try {
            return Optional.of(tokenManager.parseRefreshToken(token));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    public String serializeToken(AccessToken token) {
        return tokenManager.serializeAccessToken(token);
    }

    public String serializeToken(RefreshToken token) {
        return tokenManager.serializeRefreshToken(token);
    }

    public String serializeToken(IdToken token) {
        return tokenManager.serializeIdToken(token);
    }

}
