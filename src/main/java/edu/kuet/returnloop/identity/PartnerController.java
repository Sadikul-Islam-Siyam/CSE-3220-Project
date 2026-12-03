package edu.kuet.returnloop.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/partners")
@PreAuthorize("hasRole('ADMIN')")
class PartnerController {
    record NewPartner(@Positive long sellerId, @NotBlank @Size(max=100) String name,
            @NotBlank @Size(max=200) String address) {}
    record EditPartner(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=200) String address) {}

    private final Partners partners;
    PartnerController(Partners partners) { this.partners = partners; }

    @GetMapping List<Map<String,Object>> list() { return partners.list(); }
    @GetMapping("/{id}") Map<String,Object> find(@PathVariable long id) { return partners.find(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> add(@Valid @RequestBody NewPartner input) {
        return partners.add(input.sellerId(), input.name(), input.address());
    }

    @PutMapping("/{id}") Map<String,Object> update(@PathVariable long id, @Valid @RequestBody EditPartner input) {
        return partners.update(id, input.name(), input.address());
    }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable long id) { partners.deactivate(id); }
}
