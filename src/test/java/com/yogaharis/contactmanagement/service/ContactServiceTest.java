package com.yogaharis.contactmanagement.service;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.repository.ContactRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit test for {@link ContactService}.
 *
 * <p>Runs with Mockito only (no Spring context, no database): {@link ContactRepository} is
 * mocked, so the test covers the service's own logic: building the {@link Contact},
 * trimming and normalizing fields, and mapping the saved entity to a {@link ContactResponse}.</p>
 */
@ExtendWith(MockitoExtension.class)
public class ContactServiceTest {

    @Mock
    private ContactRepository contactRepository;

    @InjectMocks
    private ContactService contactService;

    // ---------------------------------------------------------- CREATE

    /**
     * Given a request with all fields, the contact is saved with the same values, linked to the
     * authenticated user, and the response carries a UUID ID.
     */
    @Test
    void testCreateContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .lastName("Harisistianugroho")
                .email("yoga@example.com")
                .phone("089745791234")
                .build();

        mockSaveGeneratedId();

        ArgumentCaptor<Contact> contactArgumentCaptor = ArgumentCaptor.forClass(Contact.class);

        // act
        ContactResponse response = contactService.create(user, request);

        // assert
        assertNotNull(response);
        assertNotNull(response.getId());

        assertDoesNotThrow(() -> UUID.fromString(response.getId()));

        assertEquals(UUID.fromString(response.getId()).toString(), response.getId());
        assertEquals(request.getFirstName(), response.getFirstName());
        assertEquals(request.getLastName(), response.getLastName());
        assertEquals(request.getEmail(), response.getEmail());
        assertEquals(request.getPhone(), response.getPhone());

        // verify
        verify(contactRepository).save(contactArgumentCaptor.capture());

        // The captured entity is what the service handed to the repository (before the mock set its ID).
        Contact value = contactArgumentCaptor.getValue();

        assertEquals("Yoga", value.getFirstName());
        assertEquals("Harisistianugroho", value.getLastName());
        assertEquals("yoga@example.com", value.getEmail());
        assertEquals("089745791234", value.getPhone());
        assertSame(user, value.getUser());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Given a request with only {@code firstName}, the optional fields stay {@code null}.
     */
    @Test
    void testCreateContactWithOnlyFirstName() {
        // arrange
        User user = getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .build();

        mockSaveGeneratedId();

        // act
        ContactResponse response = contactService.create(user, request);

        // assert
        assertNotNull(response);

        assertEquals(request.getFirstName(), response.getFirstName());

        assertNull(response.getLastName());
        assertNull(response.getEmail());
        assertNull(response.getPhone());

        // verify
        verify(contactRepository).save(any(Contact.class));

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Optional fields that are {@code null}, empty, or whitespace-only are normalized to {@code null}.
     *
     * @param value the raw value used for {@code lastName}, {@code email}, and {@code phone}
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void testCreateContactNormalizesOptionalFields(String value) {
        // arrange
        User user = getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName("Yoga")
                .lastName(value)
                .email(value)
                .phone(value)
                .build();

        mockSaveGeneratedId();

        // act
        ContactResponse response = contactService.create(user, request);

        // assert
        assertNull(response.getLastName());
        assertNull(response.getEmail());
        assertNull(response.getPhone());

        // verify
        verify(contactRepository).save(any(Contact.class));
        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Leading and trailing whitespace is removed from every field, including {@code firstName}.
     */
    @Test
    void testCreateContactTrimsFields() {
        // arrange
        User user = getAuthenticatedUser();

        CreateContactRequest request = CreateContactRequest.builder()
                .firstName(" Yoga ")
                .lastName(" Harisistianugroho ")
                .email(" yoga@example.com ")
                .phone(" 089745791234 ")
                .build();

        mockSaveGeneratedId();

        // act
        ContactResponse response = contactService.create(user, request);

        // assert
        assertEquals("Yoga", response.getFirstName());
        assertEquals("Harisistianugroho", response.getLastName());
        assertEquals("yoga@example.com", response.getEmail());
        assertEquals("089745791234", response.getPhone());

        // verify
        verify(contactRepository).save(any(Contact.class));
        verifyNoMoreInteractions(contactRepository);
    }

    // ---------------------------------------------------------- HELPER

    /**
     * Stubs {@code save()} to behave like the real repository: it returns the same entity
     * with a random UUID ID, imitating the ID that Hibernate generates on persist.
     */
    private void mockSaveGeneratedId(){
        when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> {
                    Contact contact = invocation.getArgument(0);

                    contact.setId(UUID.randomUUID().toString());

                    return contact;
                });
    }

    /**
     * Creates a minimal in-memory {@link User} that stands in for the authenticated user.
     *
     * @return a user with only the username set
     */
    private User getAuthenticatedUser(){
        User user = new User();
        user.setUsername("JohnDoe");

        return user;
    }
}