package com.yogaharis.contactmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Contact data returned to the client in the {@code data} field of the response envelope.
 *
 * <p>It never exposes the owner or any user credentials. Optional fields are {@code null}
 * when the contact does not have a value for them.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ContactResponse {

    /** Unique ID of the contact (a UUID string). */
    private String id;

    /** First name of the contact. */
    private String firstName;

    /** Last name of the contact, or {@code null} if not set. */
    private String lastName;

    /** Email address of the contact, or {@code null} if not set. */
    private String email;

    /** Phone number of the contact, or {@code null} if not set. */
    private String phone;
}