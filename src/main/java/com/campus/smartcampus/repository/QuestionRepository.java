package com.campus.smartcampus.repository;

import com.campus.smartcampus.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByEventIdOrderByUpvotesDescCreatedAtDesc(Long eventId);
    long countByEventId(Long eventId);
    long countByEventIdAndIsAnsweredTrue(Long eventId);

    @Modifying
    @Query("UPDATE Question q SET q.upvotes = COALESCE(q.upvotes, 0) + 1 WHERE q.id = :id")
    int incrementUpvotes(@Param("id") Long id);
}
