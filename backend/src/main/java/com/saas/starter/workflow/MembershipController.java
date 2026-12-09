package com.saas.starter.workflow;

import com.saas.starter.security.CurrentUser;
import com.saas.starter.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class MembershipController {
    public record Acceptance(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String code) {}
    private final MembershipService memberships;

    MembershipController(MembershipService memberships) { this.memberships = memberships; }

    @PostMapping("/workspaces/{org}/members")
    void directAddRetired() {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE,
                "Use workspace invitations to enroll a member");
    }

    @PostMapping("/workspaces/{org}/invitations")
    long invite(@PathVariable long org, @CurrentUser UserPrincipal user, @Valid @RequestBody Workflow.NewMember input) {
        return memberships.invite(org, user.getId(), input);
    }

    @PostMapping("/invitations/accept")
    long accept(@CurrentUser UserPrincipal user, @Valid @RequestBody Acceptance input) {
        return memberships.accept(user.getId(), input.code());
    }

    @DeleteMapping("/workspaces/{org}/members/{target}")
    long remove(@PathVariable long org, @PathVariable long target, @CurrentUser UserPrincipal user) {
        return memberships.remove(org, user.getId(), target);
    }

    @PostMapping("/workspaces/{org}/members/{target}/ownership")
    long transfer(@PathVariable long org, @PathVariable long target, @CurrentUser UserPrincipal user) {
        return memberships.transfer(org, user.getId(), target);
    }
}
