package com.tracechain.gateway.security;

/** Rôles métier portés par le jeton (revendication « roles »). */
public enum Role {
    /** Fabricant : lecture et écriture (produits, lots, opérations, rappels). */
    MANUFACTURER,
    /** Auditeur (marque cliente, organisme) : lecture et vérification d'intégrité uniquement. */
    AUDITOR;

    /** Autorité Spring Security correspondante. */
    public String authority() {
        return "ROLE_" + name();
    }
}
