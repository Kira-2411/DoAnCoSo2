package com.akashi.cinema.dto.request;

import jakarta.validation.constraints.NotNull;

public class CreateBankTransferRequest {

    @NotNull(message = "Mã đơn đặt vé không được để trống")
    private Integer bookingId;

    public CreateBankTransferRequest() {
    }

    public CreateBankTransferRequest(Integer bookingId) {
        this.bookingId = bookingId;
    }

    public Integer getBookingId() {
        return bookingId;
    }

    public void setBookingId(Integer bookingId) {
        this.bookingId = bookingId;
    }
}
