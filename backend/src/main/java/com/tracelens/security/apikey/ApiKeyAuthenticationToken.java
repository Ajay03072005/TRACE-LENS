package com.tracelens.security.apikey;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

/**
 * Spring Security authentication token representing an authenticated application API key.
 */
public class ApiKeyAuthenticationToken extends AbstractAuthenticationToken {

    private final ApplicationApiKeyContext principal;

    public ApiKeyAuthenticationToken(ApplicationApiKeyContext principal) {
        super(List.of(new SimpleGrantedAuthority("ROLE_INGESTION_CLIENT")));
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public ApplicationApiKeyContext getPrincipal() {
        return principal;
    }
}
