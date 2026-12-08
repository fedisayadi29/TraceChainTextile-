package com.tracechain.trace.model;

/** Type d'événement de la chaîne, indépendant des classes générées par protoc. */
public enum TraceEventType {
    WEAVING,
    DYEING,
    SEWING,
    QUALITY_CHECK,
    SHIPPING,
    RECALL;

    /**
     * Représentation utilisée dans le calcul du hachage : nom de la valeur d'énumération du
     * contrat gRPC (ex. "EVENT_TYPE_WEAVING"), comme documenté dans trace.proto.
     */
    public String hashToken() {
        return "EVENT_TYPE_" + name();
    }
}
