package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.dto.UpdateContactRequest;
import com.yogaharis.contactmanagement.dto.WebResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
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
 * {@code PUT /api/contacts/{contactId}}, and {@code GET /api/contacts/{contactId}}: token
 * authentication, request validation, JSON parsing, and the response envelope. No database is
 * used.</p>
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


    // ---------------------------------------------------------- HELPER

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