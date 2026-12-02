package com.akashi.cinema.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public class BookingPreviewResponse {

    private Integer showId;
    private List<SeatHoldResponse.HeldSeatItem> seats;
    private List<FoodLineItem> foods;
    private Long seatSubtotal;
    private Long foodSubtotal;
    private Long subtotal;
    private String promoCode;
    private Long discountAmount;
    private Long totalPrice;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime expiresAt;

    public BookingPreviewResponse() {
    }

    public BookingPreviewResponse(Integer showId, List<SeatHoldResponse.HeldSeatItem> seats,
                                  List<FoodLineItem> foods, Long seatSubtotal, Long foodSubtotal,
                                  Long subtotal, String promoCode, Long discountAmount,
                                  Long totalPrice, LocalDateTime expiresAt) {
        this.showId = showId;
        this.seats = seats;
        this.foods = foods;
        this.seatSubtotal = seatSubtotal;
        this.foodSubtotal = foodSubtotal;
        this.subtotal = subtotal;
        this.promoCode = promoCode;
        this.discountAmount = discountAmount;
        this.totalPrice = totalPrice;
        this.expiresAt = expiresAt;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public List<SeatHoldResponse.HeldSeatItem> getSeats() {
        return seats;
    }

    public void setSeats(List<SeatHoldResponse.HeldSeatItem> seats) {
        this.seats = seats;
    }

    public List<FoodLineItem> getFoods() {
        return foods;
    }

    public void setFoods(List<FoodLineItem> foods) {
        this.foods = foods;
    }

    public Long getSeatSubtotal() {
        return seatSubtotal;
    }

    public void setSeatSubtotal(Long seatSubtotal) {
        this.seatSubtotal = seatSubtotal;
    }

    public Long getFoodSubtotal() {
        return foodSubtotal;
    }

    public void setFoodSubtotal(Long foodSubtotal) {
        this.foodSubtotal = foodSubtotal;
    }

    public Long getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(Long subtotal) {
        this.subtotal = subtotal;
    }

    public String getPromoCode() {
        return promoCode;
    }

    public void setPromoCode(String promoCode) {
        this.promoCode = promoCode;
    }

    public Long getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(Long discountAmount) {
        this.discountAmount = discountAmount;
    }

    public Long getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(Long totalPrice) {
        this.totalPrice = totalPrice;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public static class FoodLineItem {
        private Integer foodId;
        private String name;
        private Integer quantity;
        private Long unitPrice;
        private Long lineTotal;

        public FoodLineItem() {
        }

        public FoodLineItem(Integer foodId, String name, Integer quantity, Long unitPrice, Long lineTotal) {
            this.foodId = foodId;
            this.name = name;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.lineTotal = lineTotal;
        }

        public Integer getFoodId() {
            return foodId;
        }

        public void setFoodId(Integer foodId) {
            this.foodId = foodId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getQuantity() {
            return quantity;
        }

        public void setQuantity(Integer quantity) {
            this.quantity = quantity;
        }

        public Long getUnitPrice() {
            return unitPrice;
        }

        public void setUnitPrice(Long unitPrice) {
            this.unitPrice = unitPrice;
        }

        public Long getLineTotal() {
            return lineTotal;
        }

        public void setLineTotal(Long lineTotal) {
            this.lineTotal = lineTotal;
        }
    }
}
