package com.akashi.cinema.repository;

import com.akashi.cinema.entity.Payment;
import com.akashi.cinema.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    boolean existsByTransactionId(String transactionId);

    Optional<Payment> findFirstByBookingBookingIdAndPaymentStatusOrderByPaymentIdDesc(
            Integer bookingId,
            PaymentStatus paymentStatus
    );
}
