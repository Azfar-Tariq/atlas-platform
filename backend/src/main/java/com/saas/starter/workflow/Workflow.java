package com.saas.starter.workflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;
import java.util.*;
import com.saas.starter.exception.BadRequestException;
import static com.saas.starter.domain.OrganizationMember.MemberRole.*;

import com.saas.starter.domain.OrganizationMember.MemberRole;

/** Immutable definitions. Stage numbers in the persistence and API contracts are zero-based. */
public final class Workflow {
    private Workflow() {}

    public enum FieldType { TEXT, NUMBER, DATE }
    public enum Decision { APPROVE, REJECT }
    public record Field(@NotBlank @Size(max=80) String label, @NotNull FieldType type, boolean required) {}
    public record Definition(@NotBlank @Size(max=100) String title,
            @NotEmpty @Size(max=16) List<@NotNull @Valid Field> fields,
            @NotEmpty @Size(max=8) List<@NotNull MemberRole> stages) {
        void validate() {
            if (fields.stream().map(f -> f.label().strip().toLowerCase(Locale.ROOT)).distinct().count() != fields.size())
                throw new BadRequestException("Field labels must be unique");
            if (stages.stream().anyMatch(role -> role != OWNER && role != ADMIN))
                throw new BadRequestException("Choose Admin or Owner for each approval stage");
        }
    }

    public record Submission(@Positive long definitionId, @NotNull UUID submissionKey,
            @NotNull @Size(max=16) Map<String, @NotNull @Size(max=2000) String> answers) {}
    public record Review(@NotNull Decision decision, @PositiveOrZero @NotNull Integer stage,
            @NotNull @Size(max=350) String note) {}
    public record NewMember(@NotBlank @Email @Size(max=255) String email, @NotNull MemberRole role) {}
    public record Transition(String status, int stage, String event) {}

    static void validateAnswers(List<Field> fields, Map<String,String> answers) {
        Set<String> labels = new HashSet<>();
        for (Field field : fields) {
            labels.add(field.label());
            String value = answers.getOrDefault(field.label(), "").strip();
            if (value.isEmpty()) {
                if (field.required()) throw new BadRequestException(field.label() + " is required");
                continue;
            }
            try {
                switch (field.type()) {
                    case NUMBER -> new BigDecimal(value);
                    case DATE -> LocalDate.parse(value);
                    case TEXT -> { }
                }
            } catch (NumberFormatException | DateTimeParseException ex) {
                throw new BadRequestException("Invalid value for " + field.label());
            }
        }
        if (!labels.containsAll(answers.keySet())) throw new BadRequestException("Unknown form field");
    }

    static Transition decide(String status, int stage, List<MemberRole> stages, MemberRole role,
            boolean ownRequest, Review review) {
        if (!status.equals("PENDING") || stage != review.stage())
            throw WorkspaceAccess.conflict("The request has changed. Refresh before reviewing.");
        if (ownRequest || (role != OWNER && role != stages.get(stage)))
            throw WorkspaceAccess.forbidden("A different eligible reviewer must decide this request");
        if (review.decision() == Decision.REJECT) {
            if (review.note().isBlank()) throw new BadRequestException("Give a reason for rejection");
            return new Transition("REJECTED", stage, "REJECTED");
        }
        if (stage + 1 == stages.size()) return new Transition("APPROVED", stage, "APPROVED");
        return new Transition("PENDING", stage + 1, "STAGE_APPROVED");
    }
}
