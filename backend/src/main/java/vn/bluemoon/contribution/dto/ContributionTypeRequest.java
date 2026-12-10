package vn.bluemoon.contribution.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContributionTypeRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description
) {}
