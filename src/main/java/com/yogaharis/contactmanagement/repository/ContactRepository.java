package com.yogaharis.contactmanagement.repository;

import com.yogaharis.contactmanagement.entity.Contact;
import com.yogaharis.contactmanagement.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Contact} entities.
 *
 * <p>The entity ID is the contact's UUID string. It currently relies only on the
 * standard {@link JpaRepository} operations and declares no custom queries.</p>
 */
@Repository
public interface ContactRepository extends JpaRepository<Contact, String> {

    Optional<Contact> findByUserAndId(User user, String id);
}