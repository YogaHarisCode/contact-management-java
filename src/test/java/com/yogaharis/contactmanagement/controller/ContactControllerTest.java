package com.yogaharis.contactmanagement.controller;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.dto.WebResponse;
import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.repository.ContactRepository;
import com.yogaharis.contactmanagement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for {@link ContactController}.
 *
 * <p>Boots the full Spring context with the {@code test} profile and the real database
 * ({@code contact_management_test}); nothing is mocked. It checks the whole flow of
 * {@code POST /api/contacts}: token authentication, service logic, and what is actually
 * persisted. Tables are emptied before each test.</p>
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

    @BeforeEach
    void setUp() {
        // Contacts first: they hold a foreign key to users.
        contactRepository.deleteAll();
        userRepository.deleteAll();
    }

    /**
     * A created contact is persisted with a generated UUID ID and is linked to the
     * authenticated user.
     *
     * <p>The test runs inside a test-managed transaction so the persistence context is shared
     * with the request. This lets the lazy {@code contact.getUser()} be resolved and compared
     * by identity with the user loaded from the repository.</p>
     */
    @Test
    @Transactional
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

        // Ownership: the contact points to the very same user entity as the one in the database.
        assertSame(userDb, contact.getUser());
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
        User user = getAuthenticatedUser();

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

    // ---------------------------------------------------------- HELPER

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