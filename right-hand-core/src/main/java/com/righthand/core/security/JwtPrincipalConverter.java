package com.righthand.core.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.authentication.AbstractAuthenticationToken;

public interface JwtPrincipalConverter extends Converter<Jwt, AbstractAuthenticationToken> {
}
