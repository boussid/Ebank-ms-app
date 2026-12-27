package org.example.statementservice.web;

import org.example.statementservice.batch.StatementJobService;
import org.example.statementservice.entities.Statement;
import org.example.statementservice.entities.StatementLine;
import org.example.statementservice.repository.StatementRepository;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/statements")
public class StatementController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final StatementRepository statements;
    private final StatementJobService jobs;
    private final ZoneId zone;

    public StatementController(StatementRepository statements, StatementJobService jobs,
                               @org.springframework.beans.factory.annotation.Value("${ebank.statements.zone}") ZoneId zone) {
        this.statements = statements;
        this.jobs = jobs;
        this.zone = zone;
    }

    public record StatementDetail(Statement statement, List<StatementLine> lines) {
    }

    // ----- Conseiller -----

    @PostMapping("/generate")
    public StatementJobService.JobResult generate(@RequestParam YearMonth month) throws Exception {
        return jobs.run(month);
    }

    @GetMapping
    public List<Statement> byMonth(@RequestParam YearMonth month) {
        return statements.findByMonthOrderByCustomerIdAscAccountIdAsc(month.toString());
    }

    // ----- Client -----

    @GetMapping("/mine")
    public List<Statement> mine(@AuthenticationPrincipal Jwt jwt) {
        return statements.findByCustomerIdOrderByMonthDescAccountIdAsc(customerId(jwt));
    }

    // ----- Client propriétaire ou conseiller -----

    @GetMapping("/{id}")
    public StatementDetail one(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Statement statement = readable(id, jwt);
        return new StatementDetail(statement, statement.getLines());
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Statement s = readable(id, jwt);
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Relevé E-Bank;").append(s.getMonth()).append('\n')
                .append("Compte;").append(s.getAccountId()).append('\n')
                .append("Solde d'ouverture;").append(s.getOpeningBalance()).append('\n')
                .append("Total des débits;").append(s.getTotalDebits()).append('\n')
                .append("Total des crédits;").append(s.getTotalCredits()).append('\n')
                .append("Solde de clôture;").append(s.getClosingBalance()).append("\n\n")
                .append("Date;Type;Montant;Solde après;Libellé\n");
        for (StatementLine line : s.getLines()) {
            csv.append(DATE.format(line.date().atZone(zone))).append(';')
                    .append("DEBIT".equals(line.type()) ? "Débit" : "Crédit").append(';')
                    .append(line.amount()).append(';').append(line.balanceAfter()).append(';')
                    .append(cell(line.description())).append('\n');
        }
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("releve-" + s.getMonth() + "-" + s.getAccountId().substring(0, 8) + ".csv").build().toString())
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Une demande sur le relevé d'un autre client est signalée comme introuvable. */
    private Statement readable(Long id, Jwt jwt) {
        Statement statement = statements.findById(id).orElseThrow(StatementNotFoundException::new);
        if (!isAdvisor(jwt) && !statement.getCustomerId().equals(customerId(jwt))) {
            throw new StatementNotFoundException();
        }
        return statement;
    }

    private static boolean isAdvisor(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        return realmAccess != null && realmAccess.get("roles") instanceof Collection<?> roles && roles.contains("CONSEILLER");
    }

    private static Long customerId(Jwt jwt) {
        if (jwt.getClaim("customer_id") instanceof Number id) {
            return id.longValue();
        }
        throw new AccessDeniedException("Ce compte n'est rattaché à aucun client");
    }

    /** Neutralise les formules qu'un tableur exécuterait. */
    private static String cell(String value) {
        if (value == null) return "";
        String v = value.replace(';', ',').replace('\n', ' ');
        return v.matches("^[=+\\-@].*") ? "'" + v : v;
    }

    static class StatementNotFoundException extends RuntimeException {
    }

    @ExceptionHandler(StatementNotFoundException.class)
    ProblemDetail notFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Relevé introuvable");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
