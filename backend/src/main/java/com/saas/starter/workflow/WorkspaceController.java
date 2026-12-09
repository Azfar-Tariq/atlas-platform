package com.saas.starter.workflow;

import com.saas.starter.security.CurrentUser;
import com.saas.starter.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import static com.saas.starter.workflow.Workflow.*;

@RestController
@RequestMapping("/api/v1/workspaces/{org}")
public class WorkspaceController {
    private final WorkspaceService service;
    public WorkspaceController(WorkspaceService service) { this.service = service; }

    @GetMapping
    WorkspaceService.Workspace workspace(@PathVariable long org, @CurrentUser UserPrincipal user) {
        return service.read(org,user.getId());
    }

    @PostMapping("/definitions")
    long publish(@PathVariable long org,@CurrentUser UserPrincipal user,@Valid @RequestBody Definition input) {
        return service.publish(org,user.getId(),input);
    }

    @PostMapping("/requests")
    long submit(@PathVariable long org,@CurrentUser UserPrincipal user,@Valid @RequestBody Submission input) {
        return service.submit(org,user.getId(),input);
    }

    @PostMapping("/requests/{id}/decisions")
    long review(@PathVariable long org,@PathVariable long id,@CurrentUser UserPrincipal user,@Valid @RequestBody Review input) {
        return service.review(org,user.getId(),id,input);
    }

}
