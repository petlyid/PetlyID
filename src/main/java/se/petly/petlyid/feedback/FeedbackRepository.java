package se.petly.petlyid.feedback;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    List<Feedback> findAllByOrderByCreatedAtDesc();

    long countByReadAtIsNull();

    long countBySenderHashAndCreatedAtAfter(String senderHash, Instant since);

    long countByCreatedAtAfter(Instant since);

    /** Forgets who sent old messages (the hash is only needed for the rate limit). */
    @Transactional
    @Modifying
    @Query("update Feedback f set f.senderHash = null where f.senderHash is not null and f.createdAt < :before")
    int clearSenderHashOlderThan(@Param("before") Instant before);

    @Transactional
    @Modifying
    @Query("delete from Feedback f where f.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
