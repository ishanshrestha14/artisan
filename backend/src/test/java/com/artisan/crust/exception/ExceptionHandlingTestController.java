package com.artisan.crust.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/test-errors")
class ExceptionHandlingTestController {

    record Body(@NotBlank String name) {}

    @GetMapping("/not-found")
    String notFound() {
        throw ResourceNotFoundException.of("Category", 99);
    }

    @PostMapping("/validate")
    String validate(@Valid @RequestBody Body body) {
        return body.name();
    }

    @GetMapping("/bad-arg")
    String badArg() {
        throw new IllegalArgumentException("bad input");
    }
}
