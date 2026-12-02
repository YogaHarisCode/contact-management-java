package com.yogaharis.contactmanagement.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for updating a contact ({@code PUT /api/contacts/{contactId}}).
 *
 * <p>Validated with Bean Validation when the controller receives it. The request replaces all
 * contact fields, so an optional field that is {@code null} or left out clears the stored value.
 * Failed validation is answered with {@code 400 Bad Request}.</p>
 *
 * @author Yoga Harisistianugroho
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class UpdateContactRequest {

    /** First name of the contact. Required: must not be {@code null}, empty, or blank (max 100 characters). */
    @NotBlank
    @Size(max = 100)
    private String firstName;

    /** Last name of the contact. Optional (max 100 characters). */
    @Size(max = 100)
    private String lastName;

    /**
     * Email address of the contact. Optional (max 200 characters). When present it must be a
     * well-formed email address; {@code null} and an empty string pass validation.
     */
    @Email
    @Size(max = 200)
    private String email;

    /** Phone number of the contact. Optional (max 100 characters). */
    @Size(max = 100)
    private String phone;
}