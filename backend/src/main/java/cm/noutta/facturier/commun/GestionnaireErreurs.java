package cm.noutta.facturier.commun;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Toutes les erreurs de l'API au format standard "Problem Details" (RFC 9457) :
 * { "status": 422, "title": "Règle métier", "detail": "Stock insuffisant pour ..." }
 * Le frontend affiche simplement le champ "detail".
 */
@RestControllerAdvice
public class GestionnaireErreurs extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GestionnaireErreurs.class);

    @ExceptionHandler(MetierException.class)
    public ProblemDetail regleMetier(MetierException e) {
        return probleme(HttpStatusCode.valueOf(422), "Règle métier", e.getMessage());
    }

    @ExceptionHandler(RessourceIntrouvableException.class)
    public ProblemDetail introuvable(RessourceIntrouvableException e) {
        return probleme(HttpStatus.NOT_FOUND, "Introuvable", e.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail authentification(AuthenticationException e) {
        return probleme(HttpStatus.UNAUTHORIZED, "Authentification", e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail accesRefuse(AccessDeniedException e) {
        return probleme(HttpStatus.FORBIDDEN, "Accès refusé", "Cette action est réservée au gérant.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail conflitModification(OptimisticLockingFailureException e) {
        return probleme(HttpStatus.CONFLICT, "Modification concurrente",
                "Cet élément vient d'être modifié sur un autre poste. Rechargez la page puis recommencez.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integrite(DataIntegrityViolationException e) {
        LOG.warn("Violation de contrainte en base : {}", e.getMostSpecificCause().getMessage());
        return probleme(HttpStatus.CONFLICT, "Donnée en conflit",
                "Opération refusée par la base de données (doublon ou donnée liée). Vérifiez la saisie.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail argumentInvalide(IllegalArgumentException e) {
        return probleme(HttpStatus.BAD_REQUEST, "Requête invalide", e.getMessage());
    }

        /** Toute erreur imprévue : la cause complète va dans le journal, l'utilisateur reçoit un message clair. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail erreurInattendue(Exception e) {
        LOG.error("Erreur inattendue", e);
        return probleme(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne",
                "Erreur interne du serveur. Le détail est enregistré dans le journal de l'application.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            erreurs.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        ProblemDetail pd = probleme(HttpStatus.BAD_REQUEST, "Saisie invalide",
                "Certains champs sont invalides : " + String.join(", ", erreurs.keySet()));
        pd.setProperty("erreurs", erreurs);
        return ResponseEntity.badRequest().body(pd);
    }

    private static ProblemDetail probleme(HttpStatusCode statut, String titre, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(statut, detail);
        pd.setTitle(titre);
        return pd;
    }
}
