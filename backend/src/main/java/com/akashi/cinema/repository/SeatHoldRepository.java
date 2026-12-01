package com.akashi.cinema.repository;

import com.akashi.cinema.entity.SeatHold;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface SeatHoldRepository extends JpaRepository<SeatHold, Integer> {

    @Query("SELECT sh FROM SeatHold sh " +
            "JOIN FETCH sh.seat s " +
            "WHERE sh.booking.bookingId IN :bookingIds " +
            "ORDER BY s.rowNum ASC, s.colNum ASC")
    List<SeatHold> findByBookingIdsWithSeat(@Param("bookingIds") Collection<Integer> bookingIds);

    @Query("SELECT COUNT(sh) FROM SeatHold sh WHERE sh.showtime.showId = :showId AND sh.expiresAt > :now")
    long countActiveHoldsByShowId(@Param("showId") Integer showId, @Param("now") LocalDateTime now);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM SeatHold sh WHERE sh.showtime.showId = :showId")
    int deleteByShowId(@Param("showId") Integer showId);
}

