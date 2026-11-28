package com.coderunner.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RunRequest(
        @NotBlank @Size(max = 64_000) String code,
        @Size(max = 64_000) String stdin) {
}
