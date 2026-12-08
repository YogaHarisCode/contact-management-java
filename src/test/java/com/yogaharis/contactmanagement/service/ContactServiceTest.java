package com.yogaharis.contactmanagement.service;

import com.yogaharis.contactmanagement.dto.ContactResponse;
import com.yogaharis.contactmanagement.dto.CreateContactRequest;
import com.yogaharis.contactmanagement.dto.SearchContactRequest;
import com.yogaharis.contactmanagement.dto.UpdateContactRequest;
import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import com.yogaharis.contactmanagement.repository.ContactRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit test for {@link ContactService}.
 *
 * <p>Runs with Mockito only (no Spring context, no database): {@link ContactRepository} is
 * mocked, so the test covers the service's own logic for creating, updating, retrieving,
 * searching, and deleting contacts: building or loading the {@link Contact}, trimming and
 * normalizing fields, the not-found behavior when the contact is missing or owned by another
 * user, deleting the loaded entity in order, building the page request for a search, and mapping
 * the entity to a {@link ContactResponse}. The filter predicates of a search are not executed
 * here, because they only run against a real database (see {@code ContactControllerTest}).</p>
 *
 * @author Yoga Harisistianugroho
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

    // ---------------------------------------------------------- UPDATE

    /**
     * Given an existing contact owned by the user and a request with all fields, the contact is
     * looked up by owner and ID, saved with the new values, and the response mirrors them.
     */
    @Test
    void testUpdateContactSuccess() {
        // arrange
        User owner = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, owner);

        UpdateContactRequest request = validUpdateContactRequest()
                .build();

        when(contactRepository.findByUserAndId(owner, contactId))
                .thenReturn(Optional.of(existingContact));

        // Echo the saved entity back, like the real repository does for an existing contact.
        when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // act
        ContactResponse response = contactService.update(owner, contactId, request);

        // assert
        assertNotNull(response);

        assertEquals(contactId, response.getId());
        assertEquals(request.getFirstName(), response.getFirstName());
        assertEquals(request.getLastName(), response.getLastName());
        assertEquals(request.getEmail(), response.getEmail());
        assertEquals(request.getPhone(), response.getPhone());

        // verify
        verify(contactRepository).findByUserAndId(owner, contactId);

        ArgumentCaptor<Contact> argumentCaptor = ArgumentCaptor.forClass(Contact.class);

        verify(contactRepository).save(argumentCaptor.capture());

        Contact savedContact = argumentCaptor.getValue();

        // ID and owner stay the same; only the personal fields change.
        assertEquals(contactId, savedContact.getId());

        assertSame(owner, savedContact.getUser());

        assertEquals(request.getFirstName(), savedContact.getFirstName());
        assertEquals(request.getLastName(), savedContact.getLastName());
        assertEquals(request.getEmail(), savedContact.getEmail());
        assertEquals(request.getPhone(), savedContact.getPhone());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Given a request with only {@code firstName}, the previous optional values are cleared
     * ({@code null}) because an update replaces all fields.
     */
    @Test
    void testUpdateContactWithOnlyFirstNameSuccess() {
        // arrange
        User owner = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, owner);

        UpdateContactRequest request = validUpdateContactRequest()
                .lastName(null)
                .email(null)
                .phone(null)
                .build();

        when(contactRepository.findByUserAndId(owner, contactId))
                .thenReturn(Optional.of(existingContact));

        when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // act
        ContactResponse response = contactService.update(owner, contactId, request);

        // assert
        assertNotNull(response);

        assertEquals(contactId, response.getId());
        assertEquals(request.getFirstName(), response.getFirstName());

        assertNull(response.getLastName());
        assertNull(response.getEmail());
        assertNull(response.getPhone());

        // verify
        verify(contactRepository).findByUserAndId(owner, contactId);

        ArgumentCaptor<Contact> argumentCaptor = ArgumentCaptor.forClass(Contact.class);

        verify(contactRepository).save(argumentCaptor.capture());

        Contact savedContact = argumentCaptor.getValue();

        assertEquals(contactId, savedContact.getId());

        assertSame(owner, savedContact.getUser());

        assertEquals(request.getFirstName(), savedContact.getFirstName());

        assertNull(savedContact.getLastName());
        assertNull(savedContact.getEmail());
        assertNull(savedContact.getPhone());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Optional fields that are empty or whitespace-only are normalized to {@code null} on update.
     * The {@code null} case is covered by {@link #testUpdateContactWithOnlyFirstNameSuccess()}.
     *
     * @param value the raw value used for {@code lastName}, {@code email}, and {@code phone}
     */
    @ParameterizedTest
    @ValueSource(strings = {"","   "})
    void testUpdateContactNormalizeOptionalFields(String value) {
        // arrange
        User owner = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, owner);

        UpdateContactRequest request = validUpdateContactRequest()
                .lastName(value)
                .email(value)
                .phone(value)
                .build();

        when(contactRepository.findByUserAndId(owner, contactId))
                .thenReturn(Optional.of(existingContact));

        when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // act
        ContactResponse response = contactService.update(owner, contactId, request);

        // assert
        assertNotNull(response);

        assertEquals(contactId, response.getId());
        assertEquals(request.getFirstName(), response.getFirstName());

        assertNull(response.getLastName());
        assertNull(response.getEmail());
        assertNull(response.getPhone());

        // verify
        verify(contactRepository).findByUserAndId(owner, contactId);

        ArgumentCaptor<Contact> argumentCaptor = ArgumentCaptor.forClass(Contact.class);

        verify(contactRepository).save(argumentCaptor.capture());

        Contact savedContact = argumentCaptor.getValue();

        assertEquals(contactId, savedContact.getId());

        assertSame(owner, savedContact.getUser());

        assertEquals(request.getFirstName(), savedContact.getFirstName());

        assertNull(savedContact.getLastName());
        assertNull(savedContact.getEmail());
        assertNull(savedContact.getPhone());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * Leading and trailing whitespace is removed from every field on update, including {@code firstName}.
     */
    @Test
    void testUpdateContactTrimsWhiteSpace() {
        // arrange
        User owner = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, owner);

        UpdateContactRequest request = validUpdateContactRequest()
                .firstName(" Yoga Updated ")
                .lastName(" Harisistianugroho Updated ")
                .email(" yogaUpdated@example.com ")
                .phone(" 081234567891 ")
                .build();

        when(contactRepository.findByUserAndId(owner, contactId))
                .thenReturn(Optional.of(existingContact));

        when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // act
        ContactResponse response = contactService.update(owner, contactId, request);

        // assert
        assertNotNull(response);

        assertEquals(contactId, response.getId());
        assertEquals("Yoga Updated", response.getFirstName());
        assertEquals("Harisistianugroho Updated", response.getLastName());
        assertEquals("yogaUpdated@example.com", response.getEmail());
        assertEquals("081234567891", response.getPhone());

        // verify
        verify(contactRepository).findByUserAndId(owner, contactId);

        ArgumentCaptor<Contact> argumentCaptor = ArgumentCaptor.forClass(Contact.class);

        verify(contactRepository).save(argumentCaptor.capture());

        Contact savedContact = argumentCaptor.getValue();

        assertEquals(contactId, savedContact.getId());

        assertSame(owner, savedContact.getUser());

        assertEquals("Yoga Updated", savedContact.getFirstName());
        assertEquals("Harisistianugroho Updated", savedContact.getLastName());
        assertEquals("yogaUpdated@example.com", savedContact.getEmail());
        assertEquals("081234567891", savedContact.getPhone());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * When no contact with the given ID exists for the user, the service throws
     * {@code 404 Not Found} ("Contact is not found") and nothing is saved.
     */
    @Test
    void testUpdateContactNotFound() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        UpdateContactRequest request = validUpdateContactRequest().build();

        when(contactRepository.findByUserAndId(user, contactId))
                .thenReturn(Optional.empty());

        // act
        ResponseStatusException response = assertThrows(ResponseStatusException.class, () -> contactService.update(user, contactId, request));

        // assert
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Contact is not found", response.getReason());

        // verify
        verify(contactRepository).findByUserAndId(user, contactId);
        verify(contactRepository, never()).save(any(Contact.class));
        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * A contact owned by one user cannot be updated by another user: the owner-scoped lookup
     * finds nothing for the other user, so the service answers {@code 404 Not Found} and nothing is saved.
     */
    @Test
    void testUpdateContactOwnedByAnotherUser() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, user);

        User anotherUser = getAuthenticatedAnotherUser();

        UpdateContactRequest request = validUpdateContactRequest().build();

        // The repository is queried by owner, so it finds nothing for the other user.
        when(contactRepository.findByUserAndId(anotherUser, contactId))
                .thenReturn(Optional.empty());

        // act
        ResponseStatusException response = assertThrows(ResponseStatusException.class, () -> contactService.update(anotherUser, contactId, request));

        // assert
        assertSame(user, existingContact.getUser());

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Contact is not found", response.getReason());

        // verify
        verify(contactRepository).findByUserAndId(anotherUser, contactId);
        verify(contactRepository, never()).save(any(Contact.class));
        verifyNoMoreInteractions(contactRepository);
    }

    // ---------------------------------------------------------- GET

    /**
     * Given an existing contact owned by the user, the contact is looked up by owner and ID and
     * the response mirrors its stored values. Nothing is saved.
     */
    @Test
    void testGetContactSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, user);

        when(contactRepository.findByUserAndId(user, contactId))
                .thenReturn(Optional.of(existingContact));

        // act
        ContactResponse response = contactService.get(user, contactId);

        // assert
        assertEquals(existingContact.getId(), response.getId());
        assertEquals(existingContact.getFirstName(), response.getFirstName());
        assertEquals(existingContact.getLastName(), response.getLastName());
        assertEquals(existingContact.getEmail(), response.getEmail());
        assertEquals(existingContact.getPhone(), response.getPhone());

        // verify
        verify(contactRepository).findByUserAndId(user, contactId);
        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * When no contact with the given ID exists for the user, the service throws
     * {@code 404 Not Found} ("Contact is not found").
     */
    @Test
    void testGetContactNotFound() {
        // arrange
        User user = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        when(contactRepository.findByUserAndId(user, contactId))
                .thenReturn(Optional.empty());

        // act
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> contactService.get(user, contactId));

        // assert
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Contact is not found", exception.getReason());

        // verify
        verify(contactRepository).findByUserAndId(user, contactId);
        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * A contact owned by one user cannot be read by another user: the owner-scoped lookup finds
     * nothing for the other user, so the service answers {@code 404 Not Found}, the same as for
     * a missing contact.
     */
    @Test
    void testGetContactOtherUser() {
        // arrange
        User owner = getAuthenticatedUser();

        String contactId = UUID.randomUUID().toString();

        Contact existingContact = getExistingContact(contactId, owner);

        User anotherUser = getAuthenticatedAnotherUser();

        // The repository is queried by owner, so it finds nothing for the other user.
        when(contactRepository.findByUserAndId(anotherUser, contactId))
                .thenReturn(Optional.empty());

        // act
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> contactService.get(anotherUser, contactId));

        // assert
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Contact is not found", exception.getReason());

        assertSame(owner, existingContact.getUser());
        assertNotSame(anotherUser, existingContact.getUser());

        // verify
        verify(contactRepository).findByUserAndId(anotherUser, contactId);
        verifyNoMoreInteractions(contactRepository);
    }

    // ---------------------------------------------------------- SEARCH

    /**
     * Given a request without filters, the repository is queried with the default page request
     * (page 0, size 10) and every returned contact is mapped to a {@link ContactResponse}.
     */
    @Test
    void testSearchContactWithoutFiltersSuccess() {
        // arrange
        User user = getAuthenticatedUser();

        Contact contact1 = getExistingContact(UUID.randomUUID().toString(), user);

        Contact contact2 = getExistingContact(UUID.randomUUID().toString(), user);
        contact2.setFirstName("Herfina");
        contact2.setLastName("Nabilla Zulman");
        contact2.setEmail("fina@example.com");
        contact2.setPhone("081398765432");

        SearchContactRequest request = SearchContactRequest.builder().build();

        mockSearchResult(List.of(contact1, contact2), 2);

        // act
        Page<ContactResponse> result = contactService.search(user, request);

        // assert
        assertEquals(0, result.getNumber());
        assertEquals(10, result.getSize());
        assertEquals(1, result.getTotalPages());
        assertEquals(2, result.getTotalElements());
        assertEquals(2, result.getContent().size());

        assertContactMatches(contact1, result.getContent().getFirst());
        assertContactMatches(contact2, result.getContent().getLast());

        // verify
        SearchCall call = captureSearchCall();

        assertEquals(0, call.pageable().getPageNumber());
        assertEquals(10, call.pageable().getPageSize());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * When the repository returns an empty page, the service returns an empty page with zero total
     * pages and keeps the requested page number and size.
     */
    @Test
    void testSearchContactEmptyResult() {
        // arrange
        User user = getAuthenticatedUser();

        SearchContactRequest request = SearchContactRequest.builder()
                .name("NoMatch")
                .page(1)
                .size(5)
                .build();

        when(contactRepository.findAll(ArgumentMatchers.<Specification<Contact>>any(), any(Pageable.class)))
                .thenAnswer(invocation -> Page.empty(invocation.<Pageable>getArgument(1)));

        // act
        Page<ContactResponse> result = contactService.search(user, request);

        // assert
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalPages());
        assertEquals(0, result.getTotalElements());
        assertEquals(1, result.getNumber());
        assertEquals(5, result.getSize());

        // verify
        captureSearchCall();
        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * A negative page or a size below 1 makes {@code PageRequest.of} throw
     * {@link IllegalArgumentException} before the repository is touched. The upper limit of
     * {@code size} (100) is enforced by bean validation in the web layer, not by the service.
     *
     * @param page the page number passed to the service
     * @param size the page size passed to the service
     */
    @ParameterizedTest(name = "page={0}, size={1}")
    @CsvSource({"-1, 10", "0, 0", "0, -5"})
    void testSearchContactInvalidPagination(int page, int size) {
        // arrange
        User user = getAuthenticatedUser();

        SearchContactRequest request = SearchContactRequest.builder()
                .page(page)
                .size(size)
                .build();

        // act & assert
        assertThrows(IllegalArgumentException.class, () -> contactService.search(user, request));

        // verify
        verifyNoInteractions(contactRepository);
    }

    // ---------------------------------------------------------- REMOVE

    /**
     * Given an existing contact owned by the user, the contact is looked up by owner and ID and
     * then deleted in sequence.
     */
    @Test
    void testRemoveContactSuccess() {
        // arrange
        User user = new User();
        user.setUsername("JohnDoe");

        String contactId = UUID.randomUUID().toString();

        when(contactRepository.findByUserAndId(any(User.class), anyString()))
                .thenAnswer(invocation -> {
                    Contact contact = new Contact();
                    contact.setId(invocation.getArgument(1));
                    contact.setUser(invocation.getArgument(0));
                    contact.setFirstName("Yoga");

                    return Optional.of(contact);
                });

        // act
        contactService.delete(user, contactId);

        // assert
        // Verify lookup happens before delete and passes the loaded entity with matching ID and owner.
        InOrder inOrder = inOrder(contactRepository);
        inOrder.verify(contactRepository).findByUserAndId(user, contactId);

        ArgumentCaptor<Contact> contactArgumentCaptor = ArgumentCaptor.forClass(Contact.class);
        inOrder.verify(contactRepository).delete(contactArgumentCaptor.capture());

        Contact value = contactArgumentCaptor.getValue();

        assertEquals(contactId, value.getId());
        assertEquals("Yoga", value.getFirstName());

        assertSame(user, value.getUser());

        verifyNoMoreInteractions(contactRepository);
    }

    /**
     * When no contact matches the owner and ID (missing or owned by another user), the service
     * throws {@code 404 Not Found} ("Contact is not found") and never calls {@code delete}.
     *
     * @param contactId the candidate contact ID tested (both UUID and non-UUID strings)
     */
    @ParameterizedTest
    @ValueSource(strings = {"c0957f1f-dfc0-4a61-a483-d27a83047441", "contact-id-1"})
    void testRemoveContactNotFound(String contactId) {
        // arrange
        User user = new User();
        user.setUsername("JohnDoe");

        when(contactRepository.findByUserAndId(any(User.class), anyString()))
                .thenReturn(Optional.empty());

        // act
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> contactService.delete(user, contactId));

        // assert
        // Confirm the test fixture covers both UUID and arbitrary string contactId formats.
        assertDoesNotThrow(() -> UUID.fromString("c0957f1f-dfc0-4a61-a483-d27a83047441"));
        assertThrows(IllegalArgumentException.class, () -> UUID.fromString("contact-id-1"));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Contact is not found", exception.getReason());

        verify(contactRepository).findByUserAndId(user, contactId);
        verify(contactRepository, never()).delete(any(Contact.class));

        verifyNoMoreInteractions(contactRepository);
    }


    // ---------------------------------------------------------- HELPER

    /**
     * The two arguments handed to {@code contactRepository.findAll} during a search.
     *
     * @param specification the filter built by the service
     * @param pageable      the page request built by the service
     */
    private record SearchCall(Specification<Contact> specification, Pageable pageable) {
    }

    /**
     * Stubs {@code findAll} to return the given contacts as a page that uses the {@code Pageable}
     * the service passed in.
     *
     * @param contacts the contacts on the returned page
     * @param total    the total number of matching contacts reported by the page
     */
    private void mockSearchResult(List<Contact> contacts, long total) {
        when(contactRepository.findAll(ArgumentMatchers.<Specification<Contact>>any(), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(contacts, invocation.<Pageable>getArgument(1), total));
    }

    /**
     * Verifies that {@code findAll} was called once and captures its arguments.
     *
     * @return the captured specification and page request
     */
    @SuppressWarnings("unchecked")
    private SearchCall captureSearchCall() {
        ArgumentCaptor<Specification<Contact>> specificationCaptor =
                ArgumentCaptor.forClass((Class<Specification<Contact>>) (Class<?>) Specification.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

        verify(contactRepository).findAll(specificationCaptor.capture(), pageableCaptor.capture());

        return new SearchCall(specificationCaptor.getValue(), pageableCaptor.getValue());
    }

    /**
     * Asserts that a response carries the same ID and personal fields as the given contact.
     *
     * @param expected the contact entity
     * @param actual   the response mapped from it
     */
    private void assertContactMatches(Contact expected, ContactResponse actual) {
        assertEquals(expected.getId(), actual.getId());
        assertEquals(expected.getFirstName(), actual.getFirstName());
        assertEquals(expected.getLastName(), actual.getLastName());
        assertEquals(expected.getEmail(), actual.getEmail());
        assertEquals(expected.getPhone(), actual.getPhone());
    }

    /**
     * Creates a minimal in-memory {@link User} that stands in for a second, different user.
     *
     * @return a user with only the username ({@code user2}) set
     */
    private User getAuthenticatedAnotherUser(){
        User user = new User();
        user.setUsername("user2");
        return user;
    }

    /**
     * Builds a contact as it would already exist in the database before an update.
     *
     * @param contactId the ID of the existing contact
     * @param user      the owner of the existing contact
     * @return a contact with fixed original values, the given ID, and the given owner
     */
    private Contact getExistingContact(String contactId, User user){
        Contact contact = new Contact();
        contact.setId(contactId);
        contact.setFirstName("Yoga");
        contact.setLastName("Harisistianugroho");
        contact.setEmail("yoga@example.com");
        contact.setPhone("089745791234");
        contact.setUser(user);

        return contact;
    }

    /**
     * Starts a builder pre-filled with a fully valid update request whose values differ from
     * {@link #getExistingContact(String, User)}, so a test can override just the field it cares about.
     *
     * @return a builder holding valid values for every field
     */
    private UpdateContactRequest.UpdateContactRequestBuilder validUpdateContactRequest(){
        return UpdateContactRequest.builder()
                .firstName("Yoga Updated")
                .lastName("Harisistianugroho Updated")
                .email("yogaUpdated@example.com")
                .phone("081234567891");
    }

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
        user.setUsername("user1");

        return user;
    }
}