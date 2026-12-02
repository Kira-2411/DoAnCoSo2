package com.akashi.cinema.repository;

import com.akashi.cinema.entity.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatRepository extends JpaRepository<Seat, Integer> {

    List<Seat> findByRoomRoomIdOrderByRowNumAscColNumAsc(Integer roomId);

    @Query("SELECT s FROM Seat s JOIN FETCH s.seatType WHERE s.room.roomId = :roomId AND s.isActive = true ORDER BY s.rowNum ASC, s.colNum ASC")
    List<Seat> findActiveByRoomIdWithType(@Param("roomId") Integer roomId);

    @Query("SELECT s FROM Seat s JOIN FETCH s.seatType WHERE s.seatId IN :seatIds")
    List<Seat> findBySeatIdsWithType(@Param("seatIds") java.util.Collection<Integer> seatIds);

    long countByRoomRoomIdAndIsActiveTrue(Integer roomId);
}

