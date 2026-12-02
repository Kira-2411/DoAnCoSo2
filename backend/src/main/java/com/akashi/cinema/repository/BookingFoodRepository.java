package com.akashi.cinema.repository;

import com.akashi.cinema.entity.BookingFood;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingFoodRepository extends JpaRepository<BookingFood, Integer> {

    @Query("SELECT bf FROM BookingFood bf JOIN FETCH bf.food WHERE bf.booking.bookingId = :bookingId")
    List<BookingFood> findByBookingIdWithFood(@Param("bookingId") Integer bookingId);
}
