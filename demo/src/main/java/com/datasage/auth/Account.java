package com.datasage.auth;

/** Session identity deliberately excludes the password hash. */
public record Account(long id, String username, String email) {}
