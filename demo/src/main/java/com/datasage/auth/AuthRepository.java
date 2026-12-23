package com.datasage.auth;

import java.sql.SQLException;
import java.util.Optional;

public interface AuthRepository {
    void register(String username, String email, char[] password) throws SQLException, AuthException;
    Optional<Account> authenticate(String email, char[] password) throws SQLException;
}
