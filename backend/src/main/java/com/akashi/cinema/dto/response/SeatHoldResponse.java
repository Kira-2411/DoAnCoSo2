package com.akashi.cinema.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public class SeatHoldResponse {

    private String holderToken;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime expiresAt;

    private List<HeldSeatItem> seats;

    public SeatHoldResponse() {
    }

    public SeatHoldResponse(String holderToken, LocalDateTime expiresAt, List<HeldSeatItem> seats) {
        this.holderToken = holderToken;
        this.expiresAt = expiresAt;
        this.seats = seats;
    }

    public String getHolderToken() {
        return holderToken;
    }

    public void setHolderToken(String holderToken) {
        this.holderToken = holderToken;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public List<HeldSeatItem> getSeats() {
        return seats;
    }

    public void setSeats(List<HeldSeatItem> seats) {
        this.seats = seats;
    }

    public static class HeldSeatItem {
        private Integer seatId;
        private String label;
        private Long price;

        public HeldSeatItem() {
        }

        public HeldSeatItem(Integer seatId, String label, Long price) {
            this.seatId = seatId;
            this.label = label;
            this.price = price;
        }

        public Integer getSeatId() {
            return seatId;
        }

        public void setSeatId(Integer seatId) {
            this.seatId = seatId;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public Long getPrice() {
            return price;
        }

        public void setPrice(Long price) {
            this.price = price;
        }
    }
}
