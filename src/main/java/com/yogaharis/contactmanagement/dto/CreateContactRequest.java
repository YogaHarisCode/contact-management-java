package com.yogaharis.contactmanagement.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body of {@code POST /api/contacts}.
 *
 * <p>Validated with {@code @Valid} in the controller; a violation produces a
 * {@code 400 BAD_REQUEST} response listing every invalid field. Optional fields that are
 * {@code null}, empty, or blank are stored as {@code null} by the service.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CreateContactRequest {

    /** First name of the contact. Required: must not be blank, max 100 characters. */
    @NotBlank
    @Size(max = 100)
    private String firstName;

    /** Last name of the contact. Optional, max 100 characters. */
    @Size(max = 100)
    private String lastName;

    /**
     * Email address of the contact. Optional, max 200 characters. When present it must be a
     * well-formed email address ({@code null} and the empty string pass validation; a
     * whitespace-only value does not).
     */
    @Email
    @Size(max = 200)
    private String email;

    /** Phone number of the contact. Optional, max 100 characters. */
    @Size(max = 100)
    private String phone;
}