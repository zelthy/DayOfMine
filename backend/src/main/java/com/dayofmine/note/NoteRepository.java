package com.dayofmine.note;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoteRepository extends JpaRepository<Note, Long> {
    List<Note> findAllByUserIdOrderByPinnedDescSortOrderAscUpdatedAtDescIdDesc(Long userId);
    Optional<Note> findByIdAndUserId(Long id, Long userId);

    @Query("SELECT COALESCE(MIN(n.sortOrder), 0) FROM Note n WHERE n.userId = :userId")
    int findMinSortOrderByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Note n SET n.sortOrder = :sortOrder WHERE n.id = :id AND n.userId = :userId")
    int updateSortOrder(@Param("id") Long id, @Param("userId") Long userId, @Param("sortOrder") int sortOrder);
}
