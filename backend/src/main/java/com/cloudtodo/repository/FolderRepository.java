package com.cloudtodo.repository;

import com.cloudtodo.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, String> {

    List<Folder> findByUserIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(String userId);

    Optional<Folder> findByIdAndUserId(String id, String userId);

    List<Folder> findByUserIdAndUpdatedAtAfter(String userId, Instant since);
}
