package com.tracechain.gateway.web;

/** Identifiant ou mot de passe incorrect sur /auth/token : 401 (sans préciser lequel des deux). */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("identifiant ou mot de passe incorrect");
    }
}
