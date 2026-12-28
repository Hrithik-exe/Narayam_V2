package com.narayam.pooja;

import com.narayam.auth.AuthService;
import com.narayam.pooja.PoojaDtos.NameRequest;
import com.narayam.pooja.PoojaDtos.NameResponse;
import com.narayam.pooja.PoojaDtos.PoojaRequest;
import com.narayam.pooja.PoojaDtos.PoojaResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Every logged-in role may read; only ADMIN may write. There is no DELETE. */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/deities")
    List<NameResponse> deities(@RequestParam(name = "activeOnly", defaultValue = "false") boolean activeOnly) {
        return catalog.deities(activeOnly);
    }

    @PostMapping("/deities")
    @PreAuthorize("hasRole('ADMIN')")
    NameResponse createDeity(@AuthenticationPrincipal AuthService.Principal actor,
            @Valid @RequestBody NameRequest body) {
        return catalog.createDeity(actor, body);
    }

    @PutMapping("/deities/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    NameResponse updateDeity(@AuthenticationPrincipal AuthService.Principal actor,
            @PathVariable("id") Integer id, @Valid @RequestBody NameRequest body) {
        return catalog.updateDeity(actor, id, body);
    }

    @GetMapping("/categories")
    List<NameResponse> categories(@RequestParam(name = "activeOnly", defaultValue = "false") boolean activeOnly) {
        return catalog.categories(activeOnly);
    }

    @PostMapping("/categories")
    @PreAuthorize("hasRole('ADMIN')")
    NameResponse createCategory(@AuthenticationPrincipal AuthService.Principal actor,
            @Valid @RequestBody NameRequest body) {
        return catalog.createCategory(actor, body);
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    NameResponse updateCategory(@AuthenticationPrincipal AuthService.Principal actor,
            @PathVariable("id") Integer id, @Valid @RequestBody NameRequest body) {
        return catalog.updateCategory(actor, id, body);
    }

    @GetMapping("/poojas")
    List<PoojaResponse> poojas(@RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "activeOnly", defaultValue = "false") boolean activeOnly) {
        return catalog.poojas(q, activeOnly);
    }

    @PostMapping("/poojas")
    @PreAuthorize("hasRole('ADMIN')")
    PoojaResponse createPooja(@AuthenticationPrincipal AuthService.Principal actor,
            @Valid @RequestBody PoojaRequest body) {
        return catalog.createPooja(actor, body);
    }

    @PutMapping("/poojas/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    PoojaResponse updatePooja(@AuthenticationPrincipal AuthService.Principal actor,
            @PathVariable("id") Integer id, @Valid @RequestBody PoojaRequest body) {
        return catalog.updatePooja(actor, id, body);
    }
}
