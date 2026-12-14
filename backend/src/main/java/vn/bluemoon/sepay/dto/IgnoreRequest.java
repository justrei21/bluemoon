package vn.bluemoon.sepay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record IgnoreRequest(@NotBlank @Size(max = 500) String reviewNote) {
}
