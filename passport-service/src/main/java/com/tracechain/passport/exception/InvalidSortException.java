package com.tracechain.passport.exception;

import java.util.Set;

/** Paramètre sort portant sur un champ non triable : 400. */
public class InvalidSortException extends RuntimeException {

    public InvalidSortException(String field, Set<String> allowed) {
        super("tri impossible sur '" + field + "' : champs autorisés " + allowed.stream().sorted().toList());
    }
}
