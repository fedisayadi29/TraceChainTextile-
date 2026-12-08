package com.tracechain.passport.exception;

/** Ressource demandée dans l'URI inexistante : 404. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Object id) {
        super(resource + " " + id + " introuvable");
    }
}
