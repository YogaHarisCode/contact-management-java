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
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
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
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for {@link ContactController}.
 *
 * <p>Boots the full Spring context with the {@code test} profile and the real database
 * ({@code contact_management_test}); nothing is mocked. It checks the whole flow of
 * {@code POST /api/contacts} and {@code PUT /api/contacts/{contactId}}: token authentication,
 * service logic, and what is actually persisted. Tables are emptied before each test.</p>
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
    }

    @Test
    void testGetContactOwnedByCurrentUser() {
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
                .header("X-API-TOKEN", user.getToken())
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
        assertEquals("Contact not found", response.getErrors().getMessage());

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
        Contact savedContactA = contactRepository.save(contactA);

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
        assertEquals("Contact not found", response.getErrors().getMessage());

        // verify
        Contact contactDb = contactRepository.findById(savedContactA.getId())
                .orElse(null);

        assertNotNull(contactDb);

        assertEquals(userA.getUsername(), contactDb.getUser().getUsername());
        assertEquals(savedContactA.getId(), contactDb.getId());
        assertEquals(savedContactA.getFirstName(), contactDb.getFirstName());
        assertEquals(savedContactA.getLastName(), contactDb.getLastName());
        assertEquals(savedContactA.getEmail(), contactDb.getEmail());
        assertEquals(savedContactA.getPhone(), contactDb.getPhone());
    }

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

    @Test
    void testGetContactUnauthorizedExpiredToken() {
        // arrange
        User user = getAuthenticatedUser();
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