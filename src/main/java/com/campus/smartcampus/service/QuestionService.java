package com.campus.smartcampus.service;

import com.campus.smartcampus.entity.Question;
import com.campus.smartcampus.exception.ResourceNotFoundException;
import com.campus.smartcampus.repository.EventRepository;
import com.campus.smartcampus.repository.QuestionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class QuestionService {

    private final QuestionRepository questionRepository;
    private final EventRepository eventRepository;

    @Autowired
    public QuestionService(
            QuestionRepository questionRepository,
            @Autowired(required = false) EventRepository eventRepository) {
        this.questionRepository = questionRepository;
        this.eventRepository = eventRepository;
    }

    public QuestionService(QuestionRepository questionRepository) {
        this(questionRepository, null);
    }

    @Transactional(readOnly = true)
    public List<Question> getQuestionsForEvent(Long eventId) {
        if (eventId == null) return List.of();
        return questionRepository.findByEventIdOrderByUpvotesDescCreatedAtDesc(eventId);
    }

    @Transactional(readOnly = true)
    public Question getQuestionById(Long questionId) {
        return questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found with ID: " + questionId));
    }

    public Question askQuestion(Long eventId, String studentName, String studentEmail, String questionText) {
        if (eventId == null) throw new IllegalArgumentException("Event ID is required");
        if (eventRepository != null && !eventRepository.existsById(eventId)) {
            throw new ResourceNotFoundException("Event not found with ID: " + eventId);
        }
        if (studentName == null || studentName.trim().isBlank()) throw new IllegalArgumentException("Student name is required");
        if (questionText == null || questionText.trim().isBlank()) throw new IllegalArgumentException("Question text cannot be blank");

        Question question = new Question(eventId, studentName.trim(), studentEmail != null ? studentEmail.trim() : "", questionText.trim());
        return questionRepository.save(question);
    }

    public Question upvoteQuestion(Long questionId) {
        Question q = getQuestionById(questionId);
        int updatedRows = questionRepository.incrementUpvotes(questionId);
        if (updatedRows > 0) {
            q.setUpvotes(q.getUpvotes() + 1);
            return q;
        }
        q.setUpvotes(q.getUpvotes() + 1);
        return questionRepository.save(q);
    }

    public Question toggleAnswered(Long questionId) {
        Question q = getQuestionById(questionId);
        q.setIsAnswered(!Boolean.TRUE.equals(q.getIsAnswered()));
        return questionRepository.save(q);
    }

    public void deleteQuestion(Long questionId) {
        questionRepository.deleteById(questionId);
    }

    @Transactional(readOnly = true)
    public long getUnansweredCount(Long eventId) {
        return questionRepository.countByEventId(eventId) - questionRepository.countByEventIdAndIsAnsweredTrue(eventId);
    }
}
