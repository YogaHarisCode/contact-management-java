package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.dto.UpdateContactRequest;
import com.yogaharis.contactmanagement.dto.WebResponse;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.service.ContactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for contact endpoints under {@code /api/contacts}.
 *
 * <p>Every method that declares a {@link User} parameter is authenticated through the
 * {@code X-API-TOKEN} header by {@code UserArgumentResolver}; a missing, unknown, or expired
 * token is answered with {@code 401 Unauthorized} before the method runs.</p>
 */
@RestController
@RequiredArgsConstructor
public class ContactController {

    private final ContactService contactService;

    /**
     * Creates a contact for the authenticated user ({@code POST /api/contacts}).
     *
     * <p>Consumes and produces JSON. Responds with {@code 200 OK}; validation failures
     * return {@code 400}, authentication failures return {@code 401}.</p>
     *
     * @param user    the authenticated user, resolved from the {@code X-API-TOKEN} header
     * @param request the contact data, validated with {@code @Valid}
     * @return a {@link WebResponse} whose {@code data} holds the created contact
     */
    @PostMapping(
            path = "/api/contacts",
            produces = MediaType.APPLICATION_JSON_VALUE,
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<ContactResponse> create(User user, @Valid @RequestBody CreateContactRequest request){
        ContactResponse response = contactService.create(user, request);
        return WebResponse.<ContactResponse>builder().data(response).build();
    }

    @PutMapping(
            path = "api/contacts/{contactId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<ContactResponse> update(User user, @PathVariable(value = "contactId") String contactId, @Valid @RequestBody UpdateContactRequest request){
        ContactResponse response = contactService.update(user, contactId, request);
        return WebResponse.<ContactResponse>builder().data(response).build();
    }
}