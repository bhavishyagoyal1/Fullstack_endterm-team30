package com.munimai.confirmation;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/confirmations")
@RequiredArgsConstructor
public class ConfirmationController {

    private final ConfirmationService confirmationService;

    @GetMapping
    public List<ConfirmationDtos.ConfirmationView> list(
            @RequestParam(required = false) ConfirmationStatus status
    ) {
        return confirmationService.list(status);
    }

    @GetMapping("/{token}")
    public ConfirmationDtos.ConfirmationView get(@PathVariable String token) {
        return confirmationService.view(token);
    }

    @PostMapping("/{token}/confirm")
    public ConfirmationDtos.ConfirmResponse confirm(
            @PathVariable String token,
            @Valid @RequestBody(required = false) ConfirmationDtos.ConfirmRequest request
    ) {
        return confirmationService.confirm(token, request == null
                ? new ConfirmationDtos.ConfirmRequest(null, null, null, null, null, null)
                : request);
    }

    @PostMapping("/{token}/reject")
    public ConfirmationDtos.RejectResponse reject(
            @PathVariable String token,
            @RequestBody(required = false) ConfirmationDtos.RejectRequest request
    ) {
        return confirmationService.reject(token, request);
    }
}
