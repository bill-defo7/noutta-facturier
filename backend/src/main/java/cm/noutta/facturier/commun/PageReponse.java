package cm.noutta.facturier.commun;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * Page de résultats au format JSON stable (indépendant des classes internes de Spring Data).
 */
public record PageReponse<T>(List<T> contenu, int page, int taille, long totalElements, int totalPages) {

    public static <E, T> PageReponse<T> de(Page<E> page, Function<E, T> conversion) {
        return new PageReponse<>(
                page.getContent().stream().map(conversion).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
