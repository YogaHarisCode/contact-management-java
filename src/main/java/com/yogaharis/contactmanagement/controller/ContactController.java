package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.*;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.service.ContactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for contact endpoints under {@code /api/contacts}.
 *
 * <p>Every method that declares a {@link User} parameter is authenticated through the
 * {@code X-API-TOKEN} header by {@code UserArgumentResolver}; a missing, unknown, or expired
 * token is answered with {@code 401 Unauthorized} before the method runs.</p>
 *
 * @author Yoga Harisistianugroho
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

    /**
     * Updates an existing contact of the authenticated user ({@code PUT /api/contacts/{contactId}}).
     *
     * <p>Consumes and produces JSON. All contact fields are replaced with the values from the
     * request body. Responds with {@code 200 OK}; authentication failures return {@code 401}
     * (checked first, because {@code user} is declared before the body), validation failures and
     * a missing or malformed body return {@code 400}, and a contact that does not exist or belongs
     * to another user returns {@code 404}.</p>
     *
     * @param user      the authenticated user, resolved from the {@code X-API-TOKEN} header
     * @param contactId the ID of the contact to update, taken from the URL path
     * @param request   the new contact data, validated with {@code @Valid}
     * @return a {@link WebResponse} whose {@code data} holds the updated contact
     */
    @PutMapping(
            path = "/api/contacts/{contactId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<ContactResponse> update(User user, @PathVariable(value = "contactId") String contactId, @Valid @RequestBody UpdateContactRequest request){
        ContactResponse response = contactService.update(user, contactId, request);
        return WebResponse.<ContactResponse>builder().data(response).build();
    }

    /**
     * Retrieves a single contact of the authenticated user ({@code GET /api/contacts/{contactId}}).
     *
     * <p>Produces JSON and takes no request body. Responds with {@code 200 OK}; authentication
     * failures return {@code 401}, and a contact that does not exist or belongs to another user
     * returns {@code 404}.</p>
     *
     * @param user      the authenticated user, resolved from the {@code X-API-TOKEN} header
     * @param contactId the ID of the contact to retrieve, taken from the URL path
     * @return a {@link WebResponse} whose {@code data} holds the requested contact
     */
    @GetMapping(
            path = "/api/contacts/{contactId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<ContactResponse> get(User user, @PathVariable("contactId") String contactId){
        ContactResponse response = contactService.get(user, contactId);
        return WebResponse.<ContactResponse>builder().data(response).build();
    }

    /**
     * Searches the contacts of the authenticated user ({@code GET /api/contacts}).
     *
     * <p>Produces JSON and takes no request body. The filters and paging options are read from the
     * query string into a {@link SearchContactRequest}. Responds with {@code 200 OK} (an empty
     * {@code data} list when nothing matches); authentication failures return {@code 401}
     * (checked first, because {@code user} is declared before the query parameters), and invalid
     * query parameters return {@code 400}.</p>
     *
     * @param user    the authenticated user, resolved from the {@code X-API-TOKEN} header
     * @param request the search filters and paging options, validated with {@code @Valid}
     * @return a {@link WebResponse} whose {@code data} holds the contacts of the requested page and
     *         whose {@code paging} holds the current page, total pages, and page size
     */
    @GetMapping(
            path = "/api/contacts",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<List<ContactResponse>> search(User user, @Valid @ModelAttribute SearchContactRequest request){
        Page<ContactResponse> search = contactService.search(user, request);
        return WebResponse.<List<ContactResponse>>builder()
                .data(search.getContent())
                .paging(PagingResponse.builder()
                        .currentPage(search.getNumber())
                        .totalPage(search.getTotalPages())
                        .size(search.getSize())
                        .build())
                .build();

    }

    /**
     * Deletes an existing contact of the authenticated user ({@code DELETE /api/contacts/{contactId}}).
     *
     * <p>Produces JSON and takes no request body. Responds with {@code 200 OK} and {@code "OK"} in
     * {@code data}; authentication failures return {@code 401}, and a contact that does not exist
     * or belongs to another user returns {@code 404}.</p>
     *
     * @param user      the authenticated user, resolved from the {@code X-API-TOKEN} header
     * @param contactId the ID of the contact to delete, taken from the URL path
     * @return a {@link WebResponse} whose {@code data} is {@code "OK"}
     */
    @DeleteMapping(
            path = "/api/contacts/{contactId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public WebResponse<String> delete(User user, @PathVariable("contactId") String contactId){
        contactService.delete(user, contactId);
        return WebResponse.<String>builder().data("OK").build();
    }
}