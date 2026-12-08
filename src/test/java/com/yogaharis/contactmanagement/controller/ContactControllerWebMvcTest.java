package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.*;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.repository.UserRepository;
import com.yogaharis.contactmanagement.service.ContactService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Web slice test ({@code @WebMvcTest}) for {@link ContactController}.
 *
 * <p>Only the web layer is loaded. {@link UserRepository} and {@link ContactService} are mocked,
 * so the test covers the HTTP contract of {@code POST /api/contacts},
 * {@code PUT /api/contacts/{contactId}}, {@code GET /api/contacts/{contactId}},
 * {@code GET /api/contacts} (search), and {@code DELETE /api/contacts/{contactId}}: token
 * authentication, request validation, query parameter binding, JSON parsing, and the response
 * envelope (including {@code paging}). No database is used.</p>
 *
 * @author Yoga Harisistianugroho
 */
@WebMvcTest(ContactController.class)
@AutoConfigureRestTestClient
public class ContactControllerWebMvcTest {

    @Autowired
    private RestTestClient client;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private ContactService contactService;

    private static final String VALID_TOKEN = "VALID-TOKEN";

    // ---------------------------------------------------------- CREATE

    /**
     * Given a valid token and a valid body, the endpoint returns {@code 200 OK} with the created
     * contact in {@code data}, and no credential fields leak into the response.
     */
    @Test
    void testCreateContactSuccess() {
        // arrange
        CreateContactRequest request = validCreateContactRequest().build();

        ContactResponse response = ContactResponse.builder()
                .id(UUID.randomUUID().toString())
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("08123456789")
                .build();

        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        mockContactServiceCreate(response);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(VALID_TOKEN, request);

        // assert
        responseSpec
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.errors").doesNotExist()
                .jsonPath("$.data.id").isEqualTo(response.getId())
                .jsonPath("$.data.firstName").isEqualTo(response.getFirstName())
                .jsonPath("$.data.lastName").isEqualTo(response.getLastName())
                .jsonPath("$.data.email").isEqualTo(response.getEmail())
                .jsonPath("$.data.phone").isEqualTo(response.getPhone())
                .jsonPath("$.data.password").doesNotExist()
                .jsonPath("$.data.token").doesNotExist()
                .jsonPath("$.data.tokenExpiredAt").doesNotExist();

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).create(user, request);
    }

    /**
     * A body with only {@code firstName} is accepted; the optional fields are empty in the response.
     */
    @Test
    void testCreateContactWithOnlyFirstName() {
        // arrange
        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .build();

        ContactResponse response = ContactResponse.builder()
                .id(UUID.randomUUID().toString())
                .firstName("Yoga")
                .build();

        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        mockContactServiceCreate(response);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(VALID_TOKEN, request);

        // assert
        responseSpec
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.errors").doesNotExist()
                .jsonPath("$.data.id").isEqualTo(response.getId())
                .jsonPath("$.data.firstName").isEqualTo(response.getFirstName())
                .jsonPath("$.data.lastName").isEmpty()
                .jsonPath("$.data.email").isEmpty()
                .jsonPath("$.data.phone").isEmpty()
                .jsonPath("$.data.password").doesNotExist()
                .jsonPath("$.data.token").doesNotExist()
                .jsonPath("$.data.tokenExpiredAt").doesNotExist();

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).create(user, request);
    }

    /**
     * A {@code null} or empty email is valid (it is optional) and reaches the service.
     * The service mock is not stubbed here, so the call returns {@code null} and only the status is asserted.
     *
     * @param email the {@code null} or empty email sent in the request
     */
    @ParameterizedTest
    @NullAndEmptySource
    void testCreateContactWithNullOrEmptyEmail(String email) {
        // arrange
        CreateContactRequest request = validCreateContactRequest()
                .email(email)
                .build();

        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(VALID_TOKEN, request);

        // assert
        responseSpec
                .expectStatus().isOk();

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).create(user, request);
    }

    /**
     * A missing header ({@code null}), an empty or blank token, and an unknown token are all
     * rejected with {@code 401 Unauthorized}, and the service is never called.
     *
     * @param token the token sent in {@code X-API-TOKEN}; {@code null} means the header is not sent
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "Token-Salah"})
    void testCreateContactInvalidAuthentication(String token) {
        // arrange
        CreateContactRequest request = validCreateContactRequest().build();

        // No user is stored for this token, so the repository answers Optional.empty().
        mockUserRepositoryFindByToken(null, token);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(token, request);

        // assert
        responseSpec
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.data").doesNotExist()
                .jsonPath("$.errors.code").isEqualTo(HttpStatus.UNAUTHORIZED.toString())
                .jsonPath("$.errors.message").isEqualTo("Unauthorized");

        // verify
        verifyNoInteractions(contactService);
    }

    /**
     * A known token whose expiry time is in the past is rejected with {@code 401 Unauthorized}.
     */
    @Test
    void testCreateContactValidTokenButTokenExpired() {
        // arrange
        // Override the fixture: the token exists but expired five minutes ago.
        User user = getAuthenticatedUser();
        user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());

        CreateContactRequest request = validCreateContactRequest().build();

        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(VALID_TOKEN, request);

        // assert
        responseSpec.expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.data").doesNotExist()
                .jsonPath("$.errors.code").isEqualTo(HttpStatus.UNAUTHORIZED.toString())
                .jsonPath("$.errors.message").isEqualTo("Unauthorized");

        // verify
        verifyNoInteractions(contactService);

    }

    /**
     * A truncated JSON body is rejected with {@code 400 Bad Request} and the generic
     * "Request body is missing or malformed" message.
     */
    @Test
    void testCreateContactJsonMalformed() {
        // arrange
        // Deliberately cut off in the middle of the "email" value, so it is not valid JSON.
        String brokenJson = "{\"name\": \"Budi\", \"email\": ";

        mockUserRepositoryFindByToken(getAuthenticatedUser(), VALID_TOKEN);

        // act
        client.post()
                .uri("/api/contacts")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(brokenJson)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.data").doesNotExist()
                .jsonPath("$.errors.code").isEqualTo(HttpStatus.BAD_REQUEST.toString())
                .jsonPath("$.errors.message").isEqualTo("Request body is missing or malformed");

        // verify
        verifyNoInteractions(contactService);

    }

    /**
     * Each invalid request is rejected with {@code 400 Bad Request} and a validation error that
     * names the offending field. Every case changes exactly one field of an otherwise valid
     * request, so the reported error can only come from that field.
     *
     * @param name    the scenario name, used as the display name of the test
     * @param request the invalid request body
     * @param field   the field expected in the error details
     * @param message the expected validation message for that field
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource({"invalidCreateContactRequest"})
    void testCreateContactInvalidRequest(String name, CreateContactRequest request, String field, String message) {
        // arrange
        mockUserRepositoryFindByToken(getAuthenticatedUser(), VALID_TOKEN);

        // act
        RestTestClient.ResponseSpec responseSpec = postCreate(VALID_TOKEN, request);

        // assert
        WebResponse<Void> response = responseSpec
                .expectStatus().isBadRequest()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.BAD_REQUEST.toString(), response.getErrors().getCode());
        assertEquals("Request validation failed", response.getErrors().getMessage());
        // anyMatch: the details list may hold several violations; the expected field/message pair must be one of them.
        assertTrue(() -> response.getErrors().getDetails().stream()
                .anyMatch(errorDetail ->
                        errorDetail.getField().equals(field) && errorDetail.getMessage().equals(message)));

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verifyNoInteractions(contactService);
    }

    // ---------------------------------------------------------- UPDATE

    /**
     * Given a valid token and a valid body, {@code PUT /api/contacts/{contactId}} returns
     * {@code 200 OK} with the updated contact in {@code data}; the authenticated user, the path
     * ID, and the request body are forwarded to the service.
     */
    @Test
    void testUpdateContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        UpdateContactRequest request = validUpdateContactRequest().build();

        ContactResponse contactResponse = ContactResponse.builder()
                .id("Contact-123")
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .build();

        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        when(contactService.update(user, "Contact-123", request))
                .thenReturn(contactResponse);

        // act
        WebResponse<ContactResponse> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<ContactResponse>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getErrors());

        assertEquals("Contact-123", response.getData().getId());
        assertEquals("Yoga Updated", response.getData().getFirstName());
        assertEquals("Harisistianugroho Updated", response.getData().getLastName());
        assertEquals("yogaUpdated@example.com", response.getData().getEmail());
        assertEquals("081234567891", response.getData().getPhone());

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).update(user, "Contact-123", request);
    }

    /**
     * A body with only {@code firstName} (optional fields {@code null}) is accepted and forwarded
     * to the service; the optional fields are {@code null} in the response.
     */
    @Test
    void testUpdateContactWithOnlyFirstNameSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        UpdateContactRequest request = validUpdateContactRequest()
                .lastName(null)
                .email(null)
                .phone(null)
                .build();

        ContactResponse contactResponse = ContactResponse.builder()
                .id("Contact-123")
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .build();

        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        when(contactService.update(user, "Contact-123", request))
                .thenReturn(contactResponse);

        // act
        WebResponse<ContactResponse> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<ContactResponse>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getErrors());

        assertEquals("Contact-123", response.getData().getId());
        assertEquals("Yoga Updated", response.getData().getFirstName());
        assertNull(response.getData().getLastName());
        assertNull(response.getData().getEmail());
        assertNull(response.getData().getPhone());

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).update(user, "Contact-123", request);
    }

    /**
     * Each invalid update request is rejected with {@code 400 Bad Request} and a validation error
     * that names the offending field. The service is never called.
     *
     * @param scenario the scenario name, used as the display name of the test
     * @param request  the invalid request body
     * @param field    the field expected in the error details
     * @param message  the expected validation message for that field
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource({"invalidUpdateContactRequest"})
    void testUpdateContactValidationFailed(String scenario, UpdateContactRequest request, String field, String message) {
        // arrange
        User user = getAuthenticatedUser();

        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.BAD_REQUEST.toString(), response.getErrors().getCode());
        assertEquals("Request validation failed", response.getErrors().getMessage());
        assertTrue(() -> response.getErrors().getDetails().stream()
                .anyMatch(errorDetail -> errorDetail.getField().equals(field) && errorDetail.getMessage().equals(message)));

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService, never()).update(any(User.class), anyString(), any(UpdateContactRequest.class));
    }

    /**
     * A request without the {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized};
     * neither the repository nor the service is touched.
     */
    @Test
    void testUpdateContactUnauthorizedWithoutHeader() {
        // arrange
        UpdateContactRequest request = validUpdateContactRequest().build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(userRepository, contactService);
    }

    /**
     * An empty {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized}; neither the
     * repository nor the service is touched.
     */
    @Test
    void testUpdateContactUnauthorizedBlankToken() {
        // arrange
        UpdateContactRequest request = validUpdateContactRequest().build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", "")
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(userRepository, contactService);
    }

    /**
     * A token that matches no user is rejected with {@code 401 Unauthorized} and the service is never called.
     */
    @Test
    void testUpdateContactUnauthorizedUnknownToken() {
        // arrange
        UpdateContactRequest request = validUpdateContactRequest().build();

        mockUserRepositoryFindByToken(null, "Token-tidak-dikenal");

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", "Token-tidak-dikenal")
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("Token-tidak-dikenal");
        verifyNoInteractions(contactService);
    }

    /**
     * A known token whose expiry time is in the past is rejected with {@code 401 Unauthorized}
     * and the service is never called.
     */
    @Test
    void testUpdateContactUnauthorizedExpiredToken() {
        // arrange
        User user = getAuthenticatedUser();
        user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());

        UpdateContactRequest request = validUpdateContactRequest().build();

        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verifyNoInteractions(contactService);
    }

    /**
     * Authentication wins over validation: an unknown token together with an invalid body
     * ({@code firstName} is {@code null}) is answered with {@code 401}, not {@code 400}.
     */
    @Test
    void testUpdateContactInvalidAuthenticationBeforeRequestValidation() {
        // arrange
        UpdateContactRequest request = validUpdateContactRequest()
                .firstName(null)
                .build();

        mockUserRepositoryFindByToken(null, "INVALID-TOKEN");

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", "INVALID-TOKEN")
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {})
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);
        assertNull(response.getData());

        assertEquals(
                HttpStatus.UNAUTHORIZED.toString(),
                response.getErrors().getCode()
        );

        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("INVALID-TOKEN");
        verifyNoInteractions(contactService);
    }

    /**
     * A truncated JSON body is rejected with {@code 400 Bad Request} and the generic
     * "Request body is missing or malformed" message; the service is never called.
     */
    @Test
    void testUpdateContactJsonMalformed() {
        // arrange
        // Deliberately cut off after the "firstName" key, so it is not valid JSON.
        String brokenJson = "{\"firstName\": ";

        mockUserRepositoryFindByToken(getAuthenticatedUser(), VALID_TOKEN);

        // act & assert
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", "Contact-123")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(brokenJson)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.BAD_REQUEST.toString(), response.getErrors().getCode());
        assertEquals("Request body is missing or malformed", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(contactService);
    }

    // ---------------------------------------------------------- GET

    /**
     * Given a valid token, {@code GET /api/contacts/{contactId}} returns {@code 200 OK} with the
     * contact in {@code data}; the authenticated user and the path ID are forwarded to the service.
     */
    @Test
    void testGetContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        ContactResponse contactResponse = ContactResponse.builder()
                .id(contactId)
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("081234567896")
                .build();

        when(userRepository.findByToken(VALID_TOKEN))
                .thenReturn(Optional.of(user));

        when(contactService.get(user, contactId))
                .thenReturn(contactResponse);

        // act
        WebResponse<ContactResponse> response = client.get()
                .uri("/api/contacts/{contactId}", contactId)
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<ContactResponse>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getErrors());

        assertEquals(contactId, response.getData().getId());
        assertEquals("Yoga", response.getData().getFirstName());
        assertEquals("Harisistianugroho", response.getData().getLastName());
        assertEquals("yoga@example.com", response.getData().getEmail());
        assertEquals("081234567896", response.getData().getPhone());

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).get(user, contactId);
    }

    /**
     * A request without the {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized};
     * neither the repository nor the service is touched.
     */
    @Test
    void testGetContactUnauthorizedMissingToken() {
        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(userRepository, contactService);
    }

    /**
     * A whitespace-only {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized};
     * neither the repository nor the service is touched.
     */
    @Test
    void testGetContactUnauthorizedBlankToken() {
        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .header("X-API-TOKEN", "   ")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(userRepository, contactService);
    }

    /**
     * A token that matches no user is rejected with {@code 401 Unauthorized} and the service is never called.
     */
    @Test
    void testGetContactUnauthorizedInvalidToken() {
        // arrange
        when(userRepository.findByToken("Invalid-Token"))
                .thenReturn(Optional.empty());

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .header("X-API-TOKEN", "Invalid-Token")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("Invalid-Token");
        verifyNoInteractions(contactService);
    }

    /**
     * A known token whose expiry time is in the past is rejected with {@code 401 Unauthorized}
     * and the service is never called.
     */
    @Test
    void testGetContactUnauthorizedExpiredToken() {
        // arrange
        User user = getAuthenticatedUser();
        user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());

        when(userRepository.findByToken("VALID-TOKEN"))
                .thenReturn(Optional.of(user));

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .header("X-API-TOKEN", "VALID-TOKEN")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("VALID-TOKEN");
        verifyNoInteractions(contactService);
    }

    /**
     * When the service reports {@code 404 Not Found} (the contact does not exist or belongs to
     * another user), the endpoint answers {@code 404} with the standard error body.
     */
    @Test
    void testGetContactNotFound() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        when(userRepository.findByToken("VALID-TOKEN"))
                .thenReturn(Optional.of(user));

        when(contactService.get(user, contactId))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact is not found"));

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", contactId)
                .header("X-API-TOKEN", "VALID-TOKEN")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.NOT_FOUND.toString(), response.getErrors().getCode());
        assertEquals("Contact is not found", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("VALID-TOKEN");
        verify(contactService).get(user, contactId);
    }

    // ---------------------------------------------------------- SEARCH

    /**
     * Given a valid token and no query parameters, {@code GET /api/contacts} returns {@code 200 OK}
     * with the contacts in {@code data} and the default paging in {@code paging}
     * ({@code currentPage 0}, {@code size 10}). The key must be {@code paging}, not
     * {@code pagingResponse}, and no credential fields leak into the items.
     */
    @Test
    void testSearchContactSuccessDefaultParams() {
        // arrange
        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        ContactResponse first = ContactResponse.builder()
                .id(UUID.randomUUID().toString())
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("081234567896")
                .build();

        ContactResponse second = ContactResponse.builder()
                .id(UUID.randomUUID().toString())
                .firstName("Herfina")
                .build();

        Page<ContactResponse> page = new PageImpl<>(List.of(first, second), PageRequest.of(0, 10), 2);

        when(contactService.search(any(User.class), any(SearchContactRequest.class)))
                .thenReturn(page);

        // act
        RestTestClient.ResponseSpec responseSpec = getSearch(VALID_TOKEN, "/api/contacts");

        // assert
        responseSpec
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.errors").doesNotExist()
                .jsonPath("$.data.length()").isEqualTo(2)
                .jsonPath("$.data[0].id").isEqualTo(first.getId())
                .jsonPath("$.data[0].firstName").isEqualTo("Yoga")
                .jsonPath("$.data[0].lastName").isEqualTo("Harisistianugroho")
                .jsonPath("$.data[0].email").isEqualTo("yoga@example.com")
                .jsonPath("$.data[0].phone").isEqualTo("081234567896")
                .jsonPath("$.data[1].id").isEqualTo(second.getId())
                .jsonPath("$.data[0].password").doesNotExist()
                .jsonPath("$.data[0].token").doesNotExist()
                .jsonPath("$.data[0].tokenExpiredAt").doesNotExist()
                .jsonPath("$.paging.currentPage").isEqualTo(0)
                .jsonPath("$.paging.totalPage").isEqualTo(1)
                .jsonPath("$.paging.size").isEqualTo(10)
                .jsonPath("$.pagingResponse").doesNotExist();

        // verify
        // SearchContactRequest is compared by value (@Data), so this also checks the default page and size.
        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).search(user, SearchContactRequest.builder().build());
    }

    /**
     * The {@code name}, {@code email}, {@code phone}, {@code page}, and {@code size} query
     * parameters are bound into a {@link SearchContactRequest} and forwarded to the service, and
     * the {@code paging} block reflects the page returned by the service.
     */
    @Test
    void testSearchContactSuccessWithQueryParams() {
        // arrange
        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        ContactResponse contact = ContactResponse.builder()
                .id(UUID.randomUUID().toString())
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("081234567896")
                .build();

        Page<ContactResponse> page = new PageImpl<>(List.of(contact), PageRequest.of(2, 5), 11);

        when(contactService.search(any(User.class), any(SearchContactRequest.class)))
                .thenReturn(page);

        // act
        RestTestClient.ResponseSpec responseSpec = getSearch(
                VALID_TOKEN,
                "/api/contacts?name={name}&email={email}&phone={phone}&page={page}&size={size}",
                "Yoga", "yoga@example.com", "0812", 2, 5
        );

        // assert
        responseSpec
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.errors").doesNotExist()
                .jsonPath("$.data.length()").isEqualTo(1)
                .jsonPath("$.data[0].id").isEqualTo(contact.getId())
                .jsonPath("$.paging.currentPage").isEqualTo(2)
                .jsonPath("$.paging.totalPage").isEqualTo(3)
                .jsonPath("$.paging.size").isEqualTo(5);

        // verify
        SearchContactRequest expected = SearchContactRequest.builder()
                .name("Yoga")
                .email("yoga@example.com")
                .phone("0812")
                .page(2)
                .size(5)
                .build();

        verify(userRepository).findByToken(VALID_TOKEN);
        verify(contactService).search(user, expected);
    }

    /**
     * When the service returns an empty page, the endpoint answers {@code 200 OK} with an empty
     * {@code data} array and {@code paging} with {@code totalPage 0}.
     */
    @Test
    void testSearchContactEmptyResult() {
        // arrange
        User user = getAuthenticatedUser();
        mockUserRepositoryFindByToken(user, VALID_TOKEN);

        when(contactService.search(any(User.class), any(SearchContactRequest.class)))
                .thenReturn(Page.empty(PageRequest.of(1, 5)));

        // act
        RestTestClient.ResponseSpec responseSpec = getSearch(VALID_TOKEN, "/api/contacts?page=1&size=5");

        // assert
        responseSpec
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.errors").doesNotExist()
                .jsonPath("$.data").isArray()
                .jsonPath("$.data").isEmpty()
                .jsonPath("$.paging.currentPage").isEqualTo(1)
                .jsonPath("$.paging.totalPage").isEqualTo(0)
                .jsonPath("$.paging.size").isEqualTo(5);

        // verify
        verify(contactService).search(user, SearchContactRequest.builder().page(1).size(5).build());
    }

    /**
     * Each invalid paging parameter is rejected with {@code 400 Bad Request} and a validation
     * error that names the offending parameter; the service is never called. When {@code message}
     * is {@code null} only the field name is checked (used for a value that cannot be bound to a number).
     *
     * @param scenario the scenario name, used as the display name of the test
     * @param query    the query string sent to {@code /api/contacts}
     * @param field    the field expected in the error details
     * @param message  the expected validation message, or {@code null} to skip the message check
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSearchPagination")
    void testSearchContactInvalidPagination(String scenario, String query, String field, String message) {
        // arrange
        mockUserRepositoryFindByToken(getAuthenticatedUser(), VALID_TOKEN);

        // act
        WebResponse<Void> response = getSearch(VALID_TOKEN, "/api/contacts?" + query)
                .expectStatus().isBadRequest()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.BAD_REQUEST.toString(), response.getErrors().getCode());
        assertEquals("Request validation failed", response.getErrors().getMessage());
        assertTrue(() -> response.getErrors().getDetails().stream()
                .anyMatch(errorDetail -> errorDetail.getField().equals(field)
                        && (message == null || errorDetail.getMessage().equals(message))));

        // verify
        verify(userRepository).findByToken(VALID_TOKEN);
        verifyNoInteractions(contactService);
    }

    /**
     * A missing header, an empty or blank token, an unknown token, and an expired token are all
     * rejected with {@code 401 Unauthorized}, and the service is never called.
     *
     * @param scenario the scenario name, used as the display name of the test
     * @param token    the token sent in {@code X-API-TOKEN}; {@code null} means the header is not sent
     * @param user     the user the repository returns for the token, or {@code null} for an unknown token
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("unauthorizedSearchScenarios")
    void testSearchContactUnauthorized(String scenario, String token, User user) {
        // arrange
        if (user != null) {
            mockUserRepositoryFindByToken(user, token);
        }

        // act
        WebResponse<Void> response = getSearch(token, "/api/contacts")
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verifyNoInteractions(contactService);
    }

    /**
     * Authentication wins over validation: an unknown token together with an invalid query
     * parameter ({@code page=-1}) is answered with {@code 401}, not {@code 400}.
     */
    @Test
    void testSearchContactUnauthorizedTakesPrecedenceOverInvalidPaging() {
        // arrange
        mockUserRepositoryFindByToken(null, "INVALID-TOKEN");

        // act
        WebResponse<Void> response = getSearch("INVALID-TOKEN", "/api/contacts?page=-1")
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken("INVALID-TOKEN");
        verifyNoInteractions(contactService);
    }

    // ---------------------------------------------------------- REMOVE

    /**
     * Given a valid token, {@code DELETE /api/contacts/{contactId}} returns {@code 200 OK} with
     * {@code "OK"} in {@code data} and forwards the authenticated user and path ID to the service.
     */
    @Test
    void testRemoveContactSuccess() {
        // arrange
        String tokenValid = UUID.randomUUID().toString();

        User user = new User();
        user.setUsername("JohnDoe");
        user.setToken(tokenValid);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());

        String contactId = UUID.randomUUID().toString();

        when(userRepository.findByToken(tokenValid))
                .thenReturn(Optional.of(user));

        // act
        WebResponse<String> response = client.delete()
                .uri("/api/contacts/{contactId}", contactId)
                .header("X-API-TOKEN", tokenValid)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<String>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getErrors());

        assertEquals("OK", response.getData());

        // verify
        verify(userRepository).findByToken(tokenValid);
        verify(contactService).delete(user, contactId);

        verifyNoMoreInteractions(userRepository, contactService);
    }

    /**
     * When the service throws {@code 404 Not Found} ("Contact is not found"), the endpoint
     * responds with {@code 404} and the standard error envelope.
     */
    @Test
    void testRemoveContactNotFound() {
        // arrange
        String tokenValid = UUID.randomUUID().toString();

        User user = new User();
        user.setUsername("JohnDoe");
        user.setToken(tokenValid);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());

        String contactId = UUID.randomUUID().toString();

        when(userRepository.findByToken(tokenValid))
                .thenReturn(Optional.of(user));

        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact is not found"))
                .when(contactService)
                .delete(user, contactId);

        // act
        WebResponse<Void> response = client.delete()
                .uri("/api/contacts/{contactId}", contactId)
                .header("X-API-TOKEN", tokenValid)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.NOT_FOUND.toString(), response.getErrors().getCode());
        assertEquals("Contact is not found", response.getErrors().getMessage());

        // verify
        verify(userRepository).findByToken(tokenValid);
        verify(contactService).delete(user, contactId);

        verifyNoMoreInteractions(userRepository, contactService);
    }

    /**
     * Missing header, empty token, unknown token, and expired token are rejected with
     * {@code 401 Unauthorized} before {@code contactService.delete} is invoked.
     *
     * @param scenario the scenario name, used as the display name of the test
     * @param token    the token sent in {@code X-API-TOKEN}; {@code null} omits the header
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource({"invalidTokenHeaders"})
    void testRemoveContactUnauthorized(String scenario, String token) {
        // arrange
        User user = new User();
        user.setUsername("JohnDoe");
        user.setToken(token);

        // Set a past expiry only for the expired-token scenario; other scenarios use a future expiry.
        if (scenario.equals("token kadaluwarsa")){
            user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());
        } else {
            user.setTokenExpiredAt(Instant.now().plus(Duration.ofMinutes(5)).toEpochMilli());
        }

        String contactId = UUID.randomUUID().toString();

        if (scenario.equals("token tidak valid")){
            when(userRepository.findByToken(token))
                    .thenReturn(Optional.empty());
        } else if (scenario.equals("token kadaluwarsa")){
            when(userRepository.findByToken(token))
                    .thenReturn(Optional.of(user));
        }

        // act
        WebResponse<Void> response = client.delete()
                .uri("/api/contacts/{contactId}", contactId)
                .headers(httpHeaders -> {
                    if (token != null){
                        httpHeaders.set("X-API-TOKEN", token);
                    }
                })
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(new ParameterizedTypeReference<WebResponse<Void>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertNull(response.getData());

        assertEquals(HttpStatus.UNAUTHORIZED.toString(), response.getErrors().getCode());
        assertEquals("Unauthorized", response.getErrors().getMessage());

        // verify
        if (scenario.equals("token tidak ada") || scenario.equals("token kosong")){
            verifyNoInteractions(userRepository, contactService);
        } else {
            verify(userRepository).findByToken(token);
            verify(contactService, never()).delete(user, contactId);

            verifyNoMoreInteractions(userRepository, contactService);
        }
    }


    // ---------------------------------------------------------- HELPER

    /**
     * Provides invalid {@code X-API-TOKEN} scenarios for {@code testRemoveContactUnauthorized}.
     *
     * @return arguments of (scenario name, token value or {@code null})
     */
    private static Stream<Arguments> invalidTokenHeaders(){
        return Stream.of(
                Arguments.of("token tidak ada", null),
                Arguments.of("token kosong", ""),
                Arguments.of("token tidak valid", "Invalid-Token"),
                Arguments.of("token kadaluwarsa", "Expired-Token")
        );
    }

    /**
     * Sends {@code GET} to the given URI template.
     *
     * @param token        the value of the {@code X-API-TOKEN} header; when {@code null} the header is not sent
     * @param uri          the URI template, which may contain placeholders for {@code uriVariables}
     * @param uriVariables the values for the placeholders, in order
     * @return the response spec to assert on
     */
    private RestTestClient.ResponseSpec getSearch(String token, String uri, Object... uriVariables) {
        return client.get()
                .uri(uri, uriVariables)
                .headers(httpHeaders -> {
                    if (token != null) {
                        httpHeaders.set("X-API-TOKEN", token);
                    }
                })
                .accept(MediaType.APPLICATION_JSON)
                .exchange();
    }

    /**
     * Provides the invalid paging scenarios for {@code testSearchContactInvalidPagination}.
     *
     * @return arguments of (scenario name, query string, expected field, expected message or {@code null})
     */
    private static Stream<Arguments> invalidSearchPagination() {
        return Stream.of(
                Arguments.of("negative page", "page=-1", "page", "must be greater than or equal to 0"),
                Arguments.of("zero size", "size=0", "size", "must be greater than or equal to 1"),
                Arguments.of("negative size", "size=-5", "size", "must be greater than or equal to 1"),
                Arguments.of("size above maximum", "size=101", "size", "must be less than or equal to 100"),
                Arguments.of("non numeric page", "page=abc", "page", null)
        );
    }

    /**
     * Provides the authentication failure scenarios for {@code testSearchContactUnauthorized}.
     *
     * @return arguments of (scenario name, token, user returned for that token or {@code null})
     */
    private static Stream<Arguments> unauthorizedSearchScenarios() {
        // The token exists but expired five minutes ago.
        User expired = new User();
        expired.setToken(VALID_TOKEN);
        expired.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());

        return Stream.of(
                Arguments.of("missing header", null, null),
                Arguments.of("empty token", "", null),
                Arguments.of("blank token", "   ", null),
                Arguments.of("unknown token", "Unknown-Token", null),
                Arguments.of("expired token", VALID_TOKEN, expired)
        );
    }

    /**
     * Starts a builder pre-filled with a fully valid update request, so a test can override just
     * the field it cares about.
     *
     * @return a builder holding valid values for every field
     */
    private static UpdateContactRequest.UpdateContactRequestBuilder validUpdateContactRequest(){
        return UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891");
    }

    /**
     * Provides the invalid-request scenarios for {@code testUpdateContactValidationFailed}.
     *
     * @return arguments of (scenario name, request, expected field, expected validation message)
     */
    private static Stream<Arguments>  invalidUpdateContactRequest(){
        String repeat101 = "a".repeat(101);
        // Well-formed email of 260 characters (local part 64, every domain label at most 63),
        // so only @Size(max = 200) is violated and not the @Email format rule.
        String repeat201 = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63)
                + "." + "d".repeat(63) + ".com";

        return Stream.of(
                Arguments.of(
                        "null first name",
                        validUpdateContactRequest()
                                .firstName(null)
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of("empty first name",
                        validUpdateContactRequest()
                                .firstName("")
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of(
                        "blank first name",
                        validUpdateContactRequest()
                                .firstName("   ")
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of(
                        "long first name",
                        validUpdateContactRequest()
                                .firstName(repeat101)
                                .build(),
                        "firstName",
                        "size must be between 0 and 100"
                ),
                Arguments.of(
                        "long last name",
                        validUpdateContactRequest()
                                .lastName(repeat101)
                                .build(),
                        "lastName",
                        "size must be between 0 and 100"
                ),
                Arguments.of(
                        "long email",
                        validUpdateContactRequest()
                                .email(repeat201)
                                .build(),
                        "email",
                        "size must be between 0 and 200"
                ),
                Arguments.of(
                        "email wrong format",
                        validUpdateContactRequest()
                                .email("salah_format_email")
                                .build(),
                        "email",
                        "must be a well-formed email address"
                ),
                Arguments.of(
                        "blank email",
                        validUpdateContactRequest()
                                .email("  ")
                                .build(),
                        "email",
                        "must be a well-formed email address"
                ),
                Arguments.of(
                        "long phone",
                        validUpdateContactRequest()
                                .phone(repeat101)
                                .build(),
                        "phone",
                        "size must be between 0 and 100"
                )
        );
    }

    /**
     * Creates a user whose token is {@link #VALID_TOKEN} and valid for one more day.
     *
     * @return an in-memory user that the stubbed token lookup can return
     */
    private User getAuthenticatedUser(){
        User user = new User();
        user.setToken(VALID_TOKEN);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());
        return user;
    }

    /**
     * Starts a builder pre-filled with a fully valid request, so a test can override just the
     * field it cares about.
     *
     * @return a builder holding valid values for every field
     */
    private static CreateContactRequest.CreateContactRequestBuilder validCreateContactRequest() {
        return CreateContactRequest.builder()
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("081234567896");
    }

    /**
     * Provides the invalid-request scenarios for {@code testCreateContactInvalidRequest}.
     *
     * @return arguments of (scenario name, request, expected field, expected validation message)
     */
    private static Stream<Arguments> invalidCreateContactRequest() {
        String repeat101 = "a".repeat(101);
        // Well-formed email of 260 characters (local part 64, every domain label at most 63),
        // so only @Size(max = 200) is violated and not the @Email format rule.
        String repeat201 = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63)
                + "." + "d".repeat(63) + ".com";

        return Stream.of(
                Arguments.of(
                        "null first name",
                        validCreateContactRequest()
                                .firstName(null)
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of("empty first name",
                        validCreateContactRequest()
                                .firstName("")
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of(
                        "blank first name",
                        validCreateContactRequest()
                                .firstName("   ")
                                .build(),
                        "firstName",
                        "must not be blank"
                ),
                Arguments.of(
                        "long first name",
                        validCreateContactRequest()
                                .firstName(repeat101)
                                .build(),
                        "firstName",
                        "size must be between 0 and 100"
                ),
                Arguments.of(
                        "long last name",
                        validCreateContactRequest()
                                .lastName(repeat101)
                                .build(),
                        "lastName",
                        "size must be between 0 and 100"
                ),
                Arguments.of(
                        "long email",
                        validCreateContactRequest()
                                .email(repeat201)
                                .build(),
                        "email",
                        "size must be between 0 and 200"
                ),
                Arguments.of(
                        "email wrong format",
                        validCreateContactRequest()
                                .email("salah_format_email")
                                .build(),
                        "email",
                        "must be a well-formed email address"
                ),
                Arguments.of(
                        "blank email",
                        validCreateContactRequest()
                                .email("  ")
                                .build(),
                        "email",
                        "must be a well-formed email address"
                ),
                Arguments.of(
                        "long phone",
                        validCreateContactRequest()
                                .phone(repeat101)
                                .build(),
                        "phone",
                        "size must be between 0 and 100"
                )
        );
    }

    /**
     * Stubs the token lookup used by the authentication resolver.
     *
     * @param user  the user to return, or {@code null} to simulate an unknown token
     * @param token the token that {@code findByToken} is stubbed for
     */
    private void mockUserRepositoryFindByToken(User user, String token) {
        when(userRepository.findByToken(token))
                .thenReturn(Optional.ofNullable(user));
    }

    /**
     * Stubs {@link ContactService#create} to return the given response for the fixture user and any request body.
     *
     * @param response the response the mocked service returns
     */
    private void mockContactServiceCreate(ContactResponse response) {
        when(contactService.create(any(User.class), any(CreateContactRequest.class)))
                .thenReturn(response);
    }

    /**
     * Sends {@code POST /api/contacts} with a JSON body.
     *
     * @param header  the value of the {@code X-API-TOKEN} header; when {@code null} the header is not sent
     * @param request the request body
     * @return the response spec to assert on
     */
    private RestTestClient.ResponseSpec postCreate(String header, CreateContactRequest request) {
        return client.post()
                .uri("/api/contacts")
                .headers(httpHeaders -> {
                    if (header != null) {
                        httpHeaders.set("X-API-TOKEN", header);
                    }
                })
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange();
    }
}