package com.tracechain.passport.service;

import com.tracechain.passport.exception.InvalidSortException;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Traduit les paramètres page / size / sort (déjà validés en forme par le contrôleur) en
 * Pageable. Le champ de tri est contrôlé par liste blanche : un champ inconnu donne un 400
 * explicite au lieu d'une erreur de requête JPA.
 */
public final class PageRequests {

    private PageRequests() {
    }

    /**
     * @param sort format {@code champ} ou {@code champ,asc|desc} ; ordre croissant par défaut
     */
    public static Pageable of(int page, int size, String sort, Set<String> sortableFields) {
        String[] parts = sort.split(",");
        String field = parts[0];
        if (!sortableFields.contains(field)) {
            throw new InvalidSortException(field, sortableFields);
        }
        Sort.Direction direction = parts.length > 1 && parts[1].equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
        return PageRequest.of(page, size, Sort.by(direction, field));
    }
}
