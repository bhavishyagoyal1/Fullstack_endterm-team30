package com.munimai.contact;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    Optional<Contact> findByNormalizedName(String normalizedName);

    List<Contact> findByArchivedFalseOrderByNameAsc();

    List<Contact> findByArchivedTrueOrderByNameAsc();

    long countByArchivedFalse();
}
