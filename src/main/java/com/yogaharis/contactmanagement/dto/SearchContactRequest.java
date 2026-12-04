package com.yogaharis.contactmanagement.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Query parameters of {@code GET /api/contacts} (search contacts).
 *
 * <p>All parameters are optional. The text filters are combined with AND, and
 * {@code page} and {@code size} fall back to their defaults when they are not sent.</p>
 *
 * @author Yoga Harisistianugroho
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SearchContactRequest {

    /** Text that must be contained in the contact's first name or last name. Blank values are ignored. */
    private String name;

    /** Text that must be contained in the contact's email. Blank values are ignored. */
    private String email;

    /** Text that must be contained in the contact's phone. Blank values are ignored. */
    private String phone;

    /** Zero-based page number. Defaults to {@code 0}; must be at least {@code 0}. */
    @Builder.Default
    @Min(0)
    private Integer page = 0;

    /** Number of items per page. Defaults to {@code 10}; must be between {@code 1} and {@code 100}. */
    @Builder.Default
    @Min(1)
    @Max(100)
    private Integer size = 10;
}