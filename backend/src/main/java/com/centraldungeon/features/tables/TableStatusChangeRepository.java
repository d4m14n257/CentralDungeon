package com.centraldungeon.features.tables;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Reads and writes {@code table_status_changes} - the audit trail of a table's lifecycle. */
public interface TableStatusChangeRepository extends JpaRepository<TableStatusChange, String> {

    /**
     * A table's whole history, oldest first, which is how the status tab reads it.
     *
     * @param gameTableId the table
     * @return its status changes in chronological order. Never null, possibly empty
     */
    List<TableStatusChange> findByGameTable_IdOrderByCreatedAtAsc(String gameTableId);

    /**
     * The latest change that moved a table into a given status, which says where it came from.
     *
     * @param gameTableId the table
     * @param toStatus    the status it was moved into
     * @return the most recent such change, or empty when the table never entered that status
     */
    Optional<TableStatusChange> findFirstByGameTable_IdAndToStatusOrderByCreatedAtDescIdDesc(
            String gameTableId, GameTableStatus toStatus);
}
