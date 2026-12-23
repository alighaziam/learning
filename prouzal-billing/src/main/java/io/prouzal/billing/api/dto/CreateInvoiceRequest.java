package io.prouzal.billing.api.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record CreateInvoiceRequest(
 @NotBlank @Size(max=255) String learnerSubject,
 @NotBlank @Size(max=36) String courseId,
 @NotBlank @Size(max=500) String description,
 @NotNull @DecimalMin(value="0.0001") @Digits(integer=15,fraction=4) BigDecimal amount,
 @NotBlank @Pattern(regexp="[A-Z]{3}") String currency
) {}
