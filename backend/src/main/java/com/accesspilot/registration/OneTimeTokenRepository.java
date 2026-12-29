package com.accesspilot.registration;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, UUID> {
    Optional<OneTimeToken> findByTokenHashAndTokenType(String tokenHash, OneTimeToken.TokenType tokenType);
}
