package com.cloudtodo.repository;

import com.cloudtodo.entity.TodoList;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TodoListRepository extends JpaRepository<TodoList, String> {

    List<TodoList> findByUserIdAndDeletedFalseOrderByUpdatedAtDesc(String userId);

    Optional<TodoList> findByIdAndUserId(String id, String userId);

    List<TodoList> findByUserIdAndUpdatedAtAfter(String userId, java.time.Instant since);
}
