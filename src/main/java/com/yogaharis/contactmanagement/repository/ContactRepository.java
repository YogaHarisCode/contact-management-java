package com.yogaharis.contactmanagement.repository;

import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Contact} entities.
 *
 * <p>The entity ID is the contact's UUID string. Besides the standard {@link JpaRepository}
 * operations, it declares one derived query that finds a contact by its owner and ID, and it
 * extends {@link JpaSpecificationExecutor} so contacts can be searched with a dynamic
 * {@code Specification} and pagination.</p>
 *
 * @author Yoga Harisistianugroho
 */
@Repository
public interface ContactRepository extends JpaRepository<Contact, String>, JpaSpecificationExecutor<Contact> {

    /**
     * Finds a contact by its ID, but only if it belongs to the given user.
     *
     * <p>Because the owner is part of the query, a contact owned by another user is not returned,
     * which lets callers treat it the same as a contact that does not exist.</p>
     *
     * @param user the owner the contact must belong to
     * @param id   the contact's UUID string
     * @return the matching contact, or {@link Optional#empty()} if there is no contact with this ID
     *         owned by this user
     */
    Optional<Contact> findByUserAndId(User user, String id);
}