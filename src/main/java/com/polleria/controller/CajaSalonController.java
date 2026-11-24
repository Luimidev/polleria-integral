package com.polleria.controller;

import com.polleria.dto.request.CobroSalonRequest;
import com.polleria.dto.response.*;
import com.polleria.service.CajaSalonService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/atenciones")
@PreAuthorize("hasRole('CAJERO')")
public class CajaSalonController {
    private final CajaSalonService caja;
    public CajaSalonController(CajaSalonService caja) {this.caja=caja;}
    @PostMapping("/{id}/cobros")
    public ApiResponse<CobroSalonResponse> cobrar(@PathVariable Long id,@Valid @RequestBody CobroSalonRequest request) {
        return ApiResponse.ok(caja.cobrar(id,request));
    }
}
