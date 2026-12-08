package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.dto.UpdateContactRequest;
import com.yogaharis.contactmanagement.dto.WebResponse;
import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.repository.ContactRepository;
import com.yogaharis.contactmanagement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for {@link ContactController}.
 *
 * <p>Boots the full Spring context with the {@code test} profile and the real database
 * ({@code contact_management_test}); nothing is mocked. It checks the whole flow of
 * {@code POST /api/contacts}, {@code PUT /api/contacts/{contactId}},
 * {@code GET /api/contacts/{contactId}}, {@code GET /api/contacts} (search), and
 * {@code DELETE /api/contacts/{contactId}}: token authentication, service logic, query filtering
 * and paging, and what is actually persisted. Tables are emptied before each test.</p>
 *
 * @author Yoga Harisistianugroho
 */
@SpringBootTest
@AutoConfigureRestTestClient
@ActiveProfiles({"test"})
public class ContactControllerTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ContactRepository contactRepository;

    private static final String VALID_TOKEN = "Valid-Token";

    /**
     * Empties both tables before each test so every test starts from a clean database.
     */
    @BeforeEach
    void setUp() {
        // Contacts first: they hold a foreign key to users.
        contactRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ---------------------------------------------------------- CREATE

    /**
     * A created contact is persisted with a generated UUID ID and is linked to the
     * authenticated user.
     *
     * <p>Ownership is verified by loading the contact and its owner from the database and
     * comparing their usernames.</p>
     */
    @Test
    void testCreateContactPersistsContactWithGeneratedUuidAndValidOwner() {
        // arrange
        User user = getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("08123456789")
                .build();

        // act
        WebResponse<ContactResponse> response = postCreate(request)
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<ContactResponse>>() {
                })
                .returnResult()
                .getResponseBody();

        // assert
        assertNotNull(response);

        assertDoesNotThrow(() -> UUID.fromString(response.getData().getId()));

        assertEquals("Yoga", response.getData().getFirstName());
        assertEquals("Harisistianugroho", response.getData().getLastName());
        assertEquals("yoga@example.com", response.getData().getEmail());
        assertEquals("08123456789", response.getData().getPhone());

        Contact contact = contactRepository.findById(response.getData().getId())
                .orElse(null);

        assertNotNull(contact);

        assertDoesNotThrow(() -> UUID.fromString(contact.getId()));

        User userDb = userRepository.findById(user.getUsername())
                .orElse(null);

        assertNotNull(userDb);

        // Ownership: the contact in the database points to the authenticated user.
        assertEquals(userDb.getUsername(), contact.getUser().getUsername());
    }

    /**
     * Optional fields sent as {@code null} or an empty string are stored as {@code null} in the database.
     *
     * @param value the {@code null} or empty value used for {@code lastName}, {@code email}, and {@code phone}
     */
    @ParameterizedTest
    @NullAndEmptySource
    void testCreateContactPersistsNullAndEmpty(String value) {
        // arrange
        getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .lastName(value)
                .email(value)
                .phone(value)
                .build();

        // act
        WebResponse<ContactResponse> response = postCreate(request)
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<ContactResponse>>() {
                })
                .returnResult()
                .getResponseBody();


        // assert
        assertNotNull(response);

        Contact contact = contactRepository.findById(response.getData().getId())
                .orElse(null);

        assertNotNull(contact);

        assertNull(contact.getLastName());
        assertNull(contact.getEmail());
        assertNull(contact.getPhone());
    }

    // ---------------------------------------------------------- UPDATE

    /**
     * Given a contact saved for the authenticated user, {@code PUT /api/contacts/{contactId}}
     * returns the new values and the same ID, and the new values are persisted in the database.
     */
    @Test
    void testUpdateContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact saved = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<ContactResponse> response = client.put()
                .uri("/api/contacts/{contactId}", saved.getId())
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

        assertEquals(saved.getId(), response.getData().getId());
        assertEquals(request.getFirstName(), response.getData().getFirstName());
        assertEquals(request.getLastName(), response.getData().getLastName());
        assertEquals(request.getEmail(), response.getData().getEmail());
        assertEquals(request.getPhone(), response.getData().getPhone());

        // verify
        Contact contactDb = contactRepository.findById(saved.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(saved.getId(), contactDb.getId());
        assertEquals(request.getFirstName(), contactDb.getFirstName());
        assertEquals(request.getLastName(), contactDb.getLastName());
        assertEquals(request.getEmail(), contactDb.getEmail());
        assertEquals(request.getPhone(), contactDb.getPhone());
    }

    /**
     * An update with only {@code firstName} replaces the contact: the previous optional values
     * are cleared ({@code null}) in both the response and the database.
     */
    @Test
    void testUpdateContactWithOnlyFirstNameClearsOptionalFields() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact saved = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .build();

        // act
        WebResponse<ContactResponse> response = client.put()
                .uri("/api/contacts/{contactId}", saved.getId())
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

        assertEquals(saved.getId(), response.getData().getId());
        assertEquals(request.getFirstName(), response.getData().getFirstName());

        assertNull(response.getData().getLastName());
        assertNull(response.getData().getEmail());
        assertNull(response.getData().getPhone());

        // verify
        Contact contactDb = contactRepository.findById(saved.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(saved.getId(), contactDb.getId());
        assertEquals(request.getFirstName(), contactDb.getFirstName());

        assertNull(contactDb.getLastName());
        assertNull(contactDb.getEmail());
        assertNull(contactDb.getPhone());
    }

    /**
     * Updating a contact ID that does not exist returns {@code 404 Not Found} and leaves the
     * user's existing contact unchanged in the database.
     */
    @Test
    void testUpdateContactNotFound() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact saved = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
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
        Contact contactDb = contactRepository.findById(saved.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(saved.getId(), contactDb.getId());
        assertEquals(saved.getFirstName(), contactDb.getFirstName());
        assertEquals(saved.getLastName(), contactDb.getLastName());
        assertEquals(saved.getEmail(), contactDb.getEmail());
        assertEquals(saved.getPhone(), contactDb.getPhone());
    }

    /**
     * A user cannot update a contact owned by another user: the request is answered with
     * {@code 404 Not Found} (the same as a missing contact) and the contact stays unchanged.
     */
    @Test
    void testUpdateContactOwnedByAnotherUserReturnsNotFound() {
        // arrange
        User userA = new User();
        userA.setUsername("JohnDoeA");
        userA.setPassword("Hash-Password");
        userA.setName("John Doe");
        userA.setToken("Token-User-A");
        userA.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());
        User savedUserA = userRepository.save(userA);

        User userB = getAuthenticatedUser();

        // The contact belongs to user B, but the request is sent with user A's token.
        Contact contact = new Contact();
        contact.setUser(userB);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact savedContact = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", savedUserA.getToken())
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(userB.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A request without the {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized}
     * and the contact stays unchanged in the database.
     */
    @Test
    void testUpdateContactUnauthorizedWithoutHeader() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact savedContact = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", savedContact.getId())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A token that matches no user is rejected with {@code 401 Unauthorized} and the contact
     * stays unchanged in the database.
     */
    @Test
    void testUpdateContactUnauthorizedUnknownToken() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact savedContact = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", UUID.randomUUID().toString())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A token whose expiry time is in the past is rejected with {@code 401 Unauthorized} and
     * the contact stays unchanged in the database.
     */
    @Test
    void testUpdateContactUnauthorizedExpiredToken() {
        // arrange
        User user = getAuthenticatedUser();
        // Override the fixture: the token exists but expired five minutes ago.
        user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(5)).toEpochMilli());
        userRepository.save(user);

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact savedContact = contactRepository.save(contact);

        UpdateContactRequest request = UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891")
                .build();

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", user.getToken())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * Each invalid update request is rejected with {@code 400 Bad Request} and a validation
     * error that names the offending field; the stored contact stays unchanged.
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

        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<Void> response = client.put()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", user.getToken())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    // ---------------------------------------------------------- GET

    /**
     * Given a contact saved for the authenticated user, {@code GET /api/contacts/{contactId}}
     * returns {@code 200 OK} with the stored values, and the contact in the database stays
     * linked to its owner.
     */
    @Test
    void testGetContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<ContactResponse> response = client.get()
                .uri("/api/contacts/{contactId}", savedContact.getId())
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

        assertEquals(savedContact.getId(), response.getData().getId());
        assertEquals(savedContact.getFirstName(), response.getData().getFirstName());
        assertEquals(savedContact.getLastName(), response.getData().getLastName());
        assertEquals(savedContact.getEmail(), response.getData().getEmail());
        assertEquals(savedContact.getPhone(), response.getData().getPhone());

        // verify
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
    }

    /**
     * Requesting a contact ID that does not exist returns {@code 404 Not Found} and leaves the
     * user's existing contact unchanged in the database.
     */
    @Test
    void testGetContactNotFound() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", UUID.randomUUID().toString())
                .header("X-API-TOKEN", VALID_TOKEN)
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A user cannot read a contact owned by another user: the request is answered with
     * {@code 404 Not Found} (the same as a missing contact) and the other user's contact stays
     * unchanged.
     */
    @Test
    void testGetContactOtherUser() {
        // arrange
        User userA = getAuthenticatedUser();

        Contact contactA = new Contact();
        contactA.setFirstName("YogaA");
        contactA.setLastName("HarisistianugrohoA");
        contactA.setEmail("yogaA@example.com");
        contactA.setPhone("081234567896");
        contactA.setUser(userA);
        contactRepository.save(contactA);

        User userB = new User();
        userB.setUsername("JohnDoeB");
        userB.setPassword("Hash-PasswordB");
        userB.setName("John Doe B");
        userB.setToken(UUID.randomUUID().toString());
        userB.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());
        userRepository.save(userB);

        Contact contactB = new Contact();
        contactB.setFirstName("YogaB");
        contactB.setLastName("HarisistianugrohoB");
        contactB.setEmail("yogaB@example.com");
        contactB.setPhone("081234567897");
        contactB.setUser(userB);
        Contact savedContactB = contactRepository.save(contactB);

        // act
        // The request is sent with user A's token for a contact that belongs to user B.
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", savedContactB.getId())
                .header("X-API-TOKEN", VALID_TOKEN)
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
        Contact contactDb = contactRepository.findById(savedContactB.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(userB.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContactB.getId(), contactDb.getId());
        assertEquals(savedContactB.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContactB.getLastName(), contactDb.getLastName());
        assertEquals(savedContactB.getEmail(), contactDb.getEmail());
        assertEquals(savedContactB.getPhone(), contactDb.getPhone());
    }

    /**
     * A request without the {@code X-API-TOKEN} header is rejected with {@code 401 Unauthorized}
     * and the contact stays unchanged in the database.
     */
    @Test
    void testGetContactUnauthorizedMissingToken() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", savedContact.getId())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A token that matches no user is rejected with {@code 401 Unauthorized} and the contact
     * stays unchanged in the database.
     */
    @Test
    void testGetContactUnauthorizedInvalidToken() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", UUID.randomUUID().toString())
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * A token whose expiry time is in the past is rejected with {@code 401 Unauthorized} and
     * the contact stays unchanged in the database.
     */
    @Test
    void testGetContactUnauthorizedExpiredToken() {
        // arrange
        User user = getAuthenticatedUser();
        // Override the fixture: the token exists but expired one minute ago.
        user.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(1)).toEpochMilli());
        userRepository.save(user);

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081234567896");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<Void> response = client.get()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", VALID_TOKEN)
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
        Contact contactDb = contactRepository.findById(savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(user.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    // ---------------------------------------------------------- SEARCH

    /**
     * Without query parameters, the search returns only the first page (10 items) of the
     * authenticated user's own contacts, never the contacts of another user, with the default
     * {@code paging} metadata.
     *
     * <p>The expected IDs are the 10 smallest IDs of user A, assuming results are ordered by
     * {@code id} ascending. {@code ContactService.search} does not set an explicit sort yet, so
     * this ordering is not guaranteed by the production code.</p>
     */
    @Test
    void testSearchContactAllOwnedContactsDefaultPaging() {
        // arrange
        User userA = getAuthenticatedUser();
        User userB = saveUser();

        Set<String> idsA = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            idsA.add(saveContact(userA, "Yoga" + i, "Harisistianugroho", "yoga" + i + "@example.com", "081234567890").getId());
        }

        Set<String> idsB = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            idsB.add(saveContact(userB, "Budi" + i, "Santoso", "budi" + i + "@example.com", "081298765432").getId());
        }

        List<String> expectedIds = idsA.stream().sorted().limit(10).toList();

        // act
        WebResponse<List<ContactResponse>> response = getSearchOk(VALID_TOKEN, Map.of());

        // assert
        assertNotNull(response);

        assertNull(response.getErrors());

        List<String> actualIds = response.getData().stream().map(ContactResponse::getId).toList();

        assertEquals(expectedIds, actualIds);
        // None of user B's contacts may appear in user A's result.
        assertTrue(Collections.disjoint(actualIds, idsB));

        assertEquals(0, response.getPaging().getCurrentPage());
        assertEquals(10, response.getPaging().getSize());
        assertEquals(2, response.getPaging().getTotalPage());
    }

    /**
     * The {@code name} filter matches a substring of either the first name or the last name, and
     * only among the authenticated user's contacts. The test searches with different letter cases;
     * a match regardless of case relies on the database collation (the query itself does not
     * change case), which is case-insensitive for the default MySQL collation.
     */
    @Test
    void testSearchContactFilterByNameMatchesFirstNameOrLastNameCaseInsensitive() {
        // arrange
        User userA = getAuthenticatedUser();
        User userB = saveUser();

        Contact byFirstName = saveContact(userA, "Yoga", "Santoso", "a@example.com", "0811");
        Contact byLastName = saveContact(userA, "Budi", "Yogatama", "b@example.com", "0822");
        saveContact(userA, "Siti", "Rahma", "c@example.com", "0833");
        // Matches the keyword but belongs to another user, so it must not be returned.
        saveContact(userB, "Yoga", "Other", "d@example.com", "0844");

        Set<String> expectedIds = Set.of(byFirstName.getId(), byLastName.getId());

        for (String keyword : List.of("yoga", "YOGA", "oGa")) {
            // act
            WebResponse<List<ContactResponse>> response = getSearchOk(VALID_TOKEN, Map.of("name", keyword));

            // assert
            assertNotNull(response);

            Set<String> actualIds = response.getData().stream().map(ContactResponse::getId).collect(Collectors.toSet());

            assertEquals(expectedIds, actualIds, "keyword=" + keyword);
            assertEquals(2, response.getData().size());
        }
    }

    /**
     * Several filters are combined with AND: only the contact that satisfies {@code name},
     * {@code email}, and {@code phone} at the same time is returned. Each other contact fails
     * exactly one of the three filters.
     */
    @Test
    void testSearchContactFilterByEmailAndPhoneCombinedWithAnd() {
        // arrange
        User user = getAuthenticatedUser();

        Contact matching = saveContact(user, "Yoga", "Santoso", "yoga@example.com", "081100");
        // Fails the email filter.
        saveContact(user, "Yoga", "Pratama", "yoga@other.com", "081100");
        // Fails the phone filter.
        saveContact(user, "Yoga", "Wijaya", "yoga@example.com", "082200");
        // Fails the name filter.
        saveContact(user, "Budi", "Santoso", "budi@example.com", "081100");

        // act
        WebResponse<List<ContactResponse>> response = getSearchOk(
                VALID_TOKEN,
                Map.of("name", "Yoga", "email", "example.com", "phone", "0811")
        );

        // assert
        assertNotNull(response);

        assertEquals(1, response.getData().size());
        assertEquals(matching.getId(), response.getData().getFirst().getId());
        assertEquals(1, response.getPaging().getTotalPage());
    }

    /**
     * A filter with leading and trailing spaces is trimmed before matching, and filters that
     * contain only spaces are ignored (the search then behaves as if they were not sent).
     */
    @Test
    void testSearchContactTrimsAndIgnoresBlankParameters() {
        // arrange
        User user = getAuthenticatedUser();

        Contact yoga = saveContact(user, "Yoga", "Santoso", "yoga@example.com", "081100");
        Contact budi = saveContact(user, "Budi", "Pratama", "budi@example.com", "082200");

        // act
        WebResponse<List<ContactResponse>> trimmed = getSearchOk(
                VALID_TOKEN,
                Map.of("name", " Yoga ", "email", "   ", "phone", "   ")
        );

        WebResponse<List<ContactResponse>> allBlank = getSearchOk(
                VALID_TOKEN,
                Map.of("name", "   ", "email", "   ", "phone", "   ")
        );

        // assert
        assertNotNull(trimmed);
        assertEquals(List.of(yoga.getId()), trimmed.getData().stream().map(ContactResponse::getId).toList());

        assertNotNull(allBlank);
        assertEquals(
                Set.of(yoga.getId(), budi.getId()),
                allBlank.getData().stream().map(ContactResponse::getId).collect(Collectors.toSet())
        );
    }

    /**
     * With 15 contacts and a page size of 10, page 0 holds 10 items and page 1 holds the
     * remaining 5, with no item repeated between the pages, and {@code paging} reports 2 pages.
     *
     * <p>The expected pages are slices of the IDs sorted ascending, assuming results are ordered
     * by {@code id} ascending. {@code ContactService.search} does not set an explicit sort yet,
     * so this ordering is not guaranteed by the production code.</p>
     */
    @Test
    void testSearchContactPaginationAndSorting() {
        // arrange
        User user = getAuthenticatedUser();

        List<String> allIds = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            allIds.add(saveContact(user, "Yoga" + i, "Harisistianugroho", "yoga" + i + "@example.com", "081234567890").getId());
        }
        allIds.sort(String::compareTo);

        // act
        WebResponse<List<ContactResponse>> firstPage = getSearchOk(VALID_TOKEN, Map.of("page", "0", "size", "10"));
        WebResponse<List<ContactResponse>> secondPage = getSearchOk(VALID_TOKEN, Map.of("page", "1", "size", "10"));

        // assert
        assertNotNull(firstPage);
        assertNotNull(secondPage);

        List<String> firstIds = firstPage.getData().stream().map(ContactResponse::getId).toList();
        List<String> secondIds = secondPage.getData().stream().map(ContactResponse::getId).toList();

        assertEquals(allIds.subList(0, 10), firstIds);
        assertEquals(allIds.subList(10, 15), secondIds);

        // All 15 IDs appear exactly once across the two pages.
        assertEquals(15, new HashSet<>(Stream.concat(firstIds.stream(), secondIds.stream()).toList()).size());

        assertEquals(0, firstPage.getPaging().getCurrentPage());
        assertEquals(2, firstPage.getPaging().getTotalPage());
        assertEquals(10, firstPage.getPaging().getSize());

        assertEquals(1, secondPage.getPaging().getCurrentPage());
        assertEquals(2, secondPage.getPaging().getTotalPage());
        assertEquals(10, secondPage.getPaging().getSize());
    }

    /**
     * A filter that matches nothing, and a user who has no contacts at all, both return
     * {@code 200 OK} with an empty {@code data} list, {@code totalPage 0}, and the requested
     * (or default) page number and size.
     */
    @Test
    void testSearchContactEmptyResult() {
        // arrange
        User userA = getAuthenticatedUser();
        User userB = saveUser();

        saveContact(userA, "Yoga", "Santoso", "yoga@example.com", "081100");

        // act
        WebResponse<List<ContactResponse>> noMatch = getSearchOk(
                VALID_TOKEN,
                Map.of("name", "NoMatch", "page", "1", "size", "5")
        );

        // User B has no contacts of their own.
        WebResponse<List<ContactResponse>> noContacts = getSearchOk(userB.getToken(), Map.of());

        // assert
        assertNotNull(noMatch);

        assertNull(noMatch.getErrors());
        assertTrue(noMatch.getData().isEmpty());
        assertEquals(1, noMatch.getPaging().getCurrentPage());
        assertEquals(0, noMatch.getPaging().getTotalPage());
        assertEquals(5, noMatch.getPaging().getSize());

        assertNotNull(noContacts);

        assertNull(noContacts.getErrors());
        assertTrue(noContacts.getData().isEmpty());
        assertEquals(0, noContacts.getPaging().getCurrentPage());
        assertEquals(0, noContacts.getPaging().getTotalPage());
        assertEquals(10, noContacts.getPaging().getSize());
    }

    /**
     * A negative page, a size of 0, and a size above 100 are rejected with {@code 400 Bad Request}
     * and a validation error that names the offending parameter.
     *
     * @param parameter the query parameter that is sent ({@code page} or {@code size})
     * @param value     the invalid value sent for that parameter
     * @param message   the expected validation message for that parameter
     */
    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({
            "page, -1, must be greater than or equal to 0",
            "size, 0, must be greater than or equal to 1",
            "size, 101, must be less than or equal to 100"
    })
    void testSearchContactInvalidPaginationReturnsBadRequest(String parameter, String value, String message) {
        // arrange
        User user = getAuthenticatedUser();
        saveContact(user, "Yoga", "Santoso", "yoga@example.com", "081100");

        // act
        WebResponse<Void> response = getSearch(VALID_TOKEN, Map.of(parameter, value))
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
                .anyMatch(errorDetail -> errorDetail.getField().equals(parameter) && errorDetail.getMessage().equals(message)));
    }

    /**
     * A missing token, an unknown token, and an expired token are all rejected with
     * {@code 401 Unauthorized}. Contacts exist for both the valid user and the expired user, so
     * the rejection comes from authentication and not from an empty result.
     *
     * @param scenario which kind of invalid token is sent
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"missing token", "unknown token", "expired token"})
    void testSearchContactUnauthorized(String scenario) {
        // arrange
        User user = getAuthenticatedUser();
        saveContact(user, "Yoga", "Santoso", "yoga@example.com", "081100");

        // A real user whose token expired five minutes ago.
        User expiredUser = saveUser("ExpiredUser", "Expired-Token", Instant.now().minus(Duration.ofMinutes(5)));
        saveContact(expiredUser, "Budi", "Pratama", "budi@example.com", "082200");

        String token = switch (scenario) {
            case "missing token" -> null;
            case "unknown token" -> UUID.randomUUID().toString();
            default -> expiredUser.getToken();
        };

        // act
        WebResponse<Void> response = getSearch(token, Map.of())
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
    }

    // ---------------------------------------------------------- REMOVE

    // ---------------------------------------------------------- REMOVE

    /**
     * Given a contact owned by the authenticated user, {@code DELETE /api/contacts/{contactId}}
     * returns {@code 200 OK} with {@code "OK"} and removes the contact from the database.
     */
    @Test
    void testRemoveContactSuccess() {
        // arrange
        String validToken = UUID.randomUUID().toString();

        User user = new User();
        user.setUsername("JohnDoe");
        user.setPassword("Hash-Password");
        user.setName("John Doe");
        user.setToken(validToken);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        userRepository.save(user);

        Contact contact = new Contact();
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("081200000001");
        contact.setUser(user);
        Contact savedContact = contactRepository.save(contact);

        // act
        WebResponse<String> response = client.delete()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", validToken)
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

        Contact contactDb = contactRepository.findByUserAndId(user, savedContact.getId())
                .orElse(null);

        assertNull(contactDb);
    }

    /**
     * Deleting a non-existent contact ID (whether UUID or arbitrary string) returns
     * {@code 404 Not Found} with "Contact is not found".
     *
     * @param contactId the non-existent contact ID requested for deletion
     */
    @ParameterizedTest
    @ValueSource(strings = {"4c6f31f7-5d4c-444b-be36-6e9b60c0ea1c", "Contact-ID"})
    void testRemoveContactNotFound(String contactId) {
        // arrange
        String validToken = UUID.randomUUID().toString();

        User user = new User();
        user.setUsername("JohnDoe");
        user.setPassword("Hash-Password");
        user.setName("John Doe");
        user.setToken(validToken);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        userRepository.save(user);

        // act
        WebResponse<Void> response = client.delete()
                .uri("/api/contacts/{contactId}", contactId)
                .header("X-API-TOKEN", validToken)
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
    }

    /**
     * A user cannot delete a contact owned by another user: the endpoint responds with
     * {@code 404 Not Found} ("Contact is not found") and leaves the owner's contact intact.
     */
    @Test
    void testRemoveContactOwnedByAnotherUserReturnsNotFound() {
        // arrange
        String validToken1 = UUID.randomUUID().toString();

        User user1 = new User();
        user1.setUsername("JohnDoe");
        user1.setPassword("Hash-Password");
        user1.setName("John Doe");
        user1.setToken(validToken1);
        user1.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        userRepository.save(user1);

        Contact contact1 = new Contact();
        contact1.setFirstName("Yoga");
        contact1.setLastName("Harisistianugroho");
        contact1.setEmail("yoga@example.com");
        contact1.setPhone("081200000001");
        contact1.setUser(user1);
        contactRepository.save(contact1);

        String validToken2 = UUID.randomUUID().toString();

        User user2 = new User();
        user2.setUsername("JaneDoe");
        user2.setPassword("Hash-Password");
        user2.setName("Jane Doe");
        user2.setToken(validToken2);
        user2.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        userRepository.save(user2);

        Contact contact2 = new Contact();
        contact2.setFirstName("Fina");
        contact2.setLastName("Nabilla Zulman");
        contact2.setEmail("fina@example.com");
        contact2.setPhone("081200000002");
        contact2.setUser(user2);
        Contact savedContact = contactRepository.save(contact2);

        // act
        // Sent with user1's token to delete a contact belonging to user2.
        WebResponse<Void> response = client.delete()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", validToken1)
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

        Contact contactDb = contactRepository.findByUserAndId(user2, savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }

    /**
     * Deleting the same contact twice succeeds on the first call ({@code 200 OK}) and returns
     * {@code 404 Not Found} on the second call because the contact has already been removed.
     */
    @Test
    void testRemoveContactRepeatedDeletion() {
        // arrange
        String validToken1 = UUID.randomUUID().toString();

        User user1 = new User();
        user1.setUsername("JohnDoe");
        user1.setPassword("Hash-Password");
        user1.setName("John Doe");
        user1.setToken(validToken1);
        user1.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        userRepository.save(user1);

        Contact contact1 = new Contact();
        contact1.setFirstName("Yoga");
        contact1.setLastName("Harisistianugroho");
        contact1.setEmail("yoga@example.com");
        contact1.setPhone("081200000001");
        contact1.setUser(user1);
        Contact savedContact = contactRepository.save(contact1);

        // act
        client.delete()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", validToken1)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk();

        // act 2
        client.delete()
                .uri("/api/contacts/{contactId}", savedContact.getId())
                .header("X-API-TOKEN", validToken1)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isNotFound();
    }

    /**
     * Missing, empty, unknown, and expired {@code X-API-TOKEN} values are rejected with
     * {@code 401 Unauthorized} and leave the contact untouched in the database.
     *
     * @param token the token sent in {@code X-API-TOKEN}; {@code null} omits the header
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Unknown-Token", "Valid-Token"})
    void testRemoveContactUnauthorized(String token) {
        // arrange
        String validToken = "Valid-Token";

        User user1 = new User();
        user1.setUsername("JohnDoe");
        user1.setPassword("Hash-Password");
        user1.setName("John Doe");
        user1.setToken(validToken);
        // Only the "Valid-Token" case simulates an expired token for this fixture user.
        if (Objects.nonNull(token) && token.equals("Valid-Token")){
            user1.setTokenExpiredAt(Instant.now().minus(Duration.ofMinutes(21)).toEpochMilli());
        } else {
            user1.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(21)).toEpochMilli());
        }

        userRepository.save(user1);

        Contact contact1 = new Contact();
        contact1.setFirstName("Yoga");
        contact1.setLastName("Harisistianugroho");
        contact1.setEmail("yoga@example.com");
        contact1.setPhone("081200000001");
        contact1.setUser(user1);
        Contact savedContact = contactRepository.save(contact1);

        // act
        WebResponse<Void> response = client.delete()
                .uri("/api/contacts/{contactId}", savedContact.getId())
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

        Contact contactDb = contactRepository.findByUserAndId(user1, savedContact.getId())
                .orElse(null);

        assertNotNull(contactDb);
        assertNotNull(contactDb);
        assertEquals(savedContact.getId(), contactDb.getId());
        assertEquals(savedContact.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContact.getLastName(), contactDb.getLastName());
        assertEquals(savedContact.getEmail(), contactDb.getEmail());
        assertEquals(savedContact.getPhone(), contactDb.getPhone());
    }


    // ---------------------------------------------------------- HELPER

    /**
     * Saves a user whose token is valid for one more day.
     *
     * @return the saved user
     */
    private User saveUser() {
        return saveUser("JohnDoeB", "Token-B", Instant.now().plus(Duration.ofDays(1)));
    }

    /**
     * Saves a user with the given token and expiry time.
     *
     * @param username  the username (primary key) of the user
     * @param token     the API token of the user
     * @param expiredAt the moment the token expires
     * @return the saved user
     */
    private User saveUser(String username, String token, Instant expiredAt) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("Hash-Password");
        user.setName(username);
        user.setToken(token);
        user.setTokenExpiredAt(expiredAt.toEpochMilli());
        return userRepository.save(user);
    }

    /**
     * Saves a contact owned by the given user.
     *
     * @param user      the owner of the contact
     * @param firstName the first name
     * @param lastName  the last name
     * @param email     the email
     * @param phone     the phone number
     * @return the saved contact, including its generated ID
     */
    private Contact saveContact(User user, String firstName, String lastName, String email, String phone) {
        Contact contact = new Contact();
        contact.setUser(user);
        contact.setFirstName(firstName);
        contact.setLastName(lastName);
        contact.setEmail(email);
        contact.setPhone(phone);
        return contactRepository.save(contact);
    }

    /**
     * Sends {@code GET /api/contacts} with the given query parameters.
     *
     * @param token  the value of the {@code X-API-TOKEN} header; when {@code null} the header is not sent
     * @param params the query parameters (name to value); values are passed as URI variables so special characters are encoded
     * @return the response spec to assert on
     */
    private RestTestClient.ResponseSpec getSearch(String token, Map<String, String> params) {
        List<Map.Entry<String, String>> entries = new ArrayList<>(params.entrySet());

        String uri = "/api/contacts" + (entries.isEmpty() ? "" : "?" + entries.stream()
                .map(entry -> entry.getKey() + "={" + entry.getKey() + "}")
                .collect(Collectors.joining("&")));

        Object[] values = entries.stream().map(Map.Entry::getValue).toArray();

        return client.get()
                .uri(uri, values)
                .headers(httpHeaders -> {
                    if (token != null) {
                        httpHeaders.set("X-API-TOKEN", token);
                    }
                })
                .accept(MediaType.APPLICATION_JSON)
                .exchange();
    }

    /**
     * Sends {@code GET /api/contacts}, expects {@code 200 OK}, and reads the body.
     *
     * @param token  the value of the {@code X-API-TOKEN} header
     * @param params the query parameters (name to value)
     * @return the parsed response, with the contacts in {@code data} and the paging metadata in {@code paging}
     */
    private WebResponse<List<ContactResponse>> getSearchOk(String token, Map<String, String> params) {
        return getSearch(token, params)
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<WebResponse<List<ContactResponse>>>() {
                })
                .returnResult()
                .getResponseBody();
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
    private static Stream<Arguments> invalidUpdateContactRequest(){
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
     * Sends {@code POST /api/contacts} with {@link #VALID_TOKEN} and a JSON body.
     *
     * @param request the request body
     * @return the response spec to assert on
     */
    private RestTestClient.ResponseSpec postCreate(CreateContactRequest request){
        return client.post()
                .uri("/api/contacts")
                .header("X-API-TOKEN", VALID_TOKEN)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange();
    }

    /**
     * Saves a user in the database whose token is {@link #VALID_TOKEN} and valid for one more day.
     *
     * @return the saved user, which the request authenticates as
     */
    private User getAuthenticatedUser(){
        User user = new User();
        user.setUsername("JohnDoe");
        user.setPassword("Hash-Password");
        user.setName("John Doe");
        user.setToken(VALID_TOKEN);
        user.setTokenExpiredAt(Instant.now().plus(Duration.ofDays(1)).toEpochMilli());
        return userRepository.save(user);
    }
}