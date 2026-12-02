package com.akashi.cinema.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public class BookingResponse {

    private Integer bookingId;
    private String bookingCode;
    private Integer showId;
    private String movieTitle;
    private String roomName;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime startTime;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime endTime;

    private String channel;
    private String bookingStatus;
    private List<SeatHoldResponse.HeldSeatItem> seats;
    private List<BookingPreviewResponse.FoodLineItem> foods;
    private Long seatSubtotal;
    private Long foodSubtotal;
    private Long subtotal;
    private String promoCode;
    private Long discountAmount;
    private Long totalPrice;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime expiresAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    public BookingResponse() {
    }

    public BookingResponse(Integer bookingId, String bookingCode, Integer showId, String movieTitle,
                           String roomName, LocalDateTime startTime, LocalDateTime endTime,
                           String channel, String bookingStatus, List<SeatHoldResponse.HeldSeatItem> seats,
                           List<BookingPreviewResponse.FoodLineItem> foods, Long seatSubtotal,
                           Long foodSubtotal, Long subtotal, String promoCode, Long discountAmount,
                           Long totalPrice, LocalDateTime expiresAt, LocalDateTime createdAt) {
        this.bookingId = bookingId;
        this.bookingCode = bookingCode;
        this.showId = showId;
        this.movieTitle = movieTitle;
        this.roomName = roomName;
        this.startTime = startTime;
        this.endTime = endTime;
        this.channel = channel;
        this.bookingStatus = bookingStatus;
        this.seats = seats;
        this.foods = foods;
        this.seatSubtotal = seatSubtotal;
        this.foodSubtotal = foodSubtotal;
        this.subtotal = subtotal;
        this.promoCode = promoCode;
        this.discountAmount = discountAmount;
        this.totalPrice = totalPrice;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public Integer getBookingId() {
        return bookingId;
    }

    public void setBookingId(Integer bookingId) {
        this.bookingId = bookingId;
    }

    public String getBookingCode() {
        return bookingCode;
    }

    public void setBookingCode(String bookingCode) {
        this.bookingCode = bookingCode;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getBookingStatus() {
        return bookingStatus;
    }

    public void setBookingStatus(String bookingStatus) {
        this.bookingStatus = bookingStatus;
    }

    public List<SeatHoldResponse.HeldSeatItem> getSeats() {
        return seats;
    }

    public void setSeats(List<SeatHoldResponse.HeldSeatItem> seats) {
        this.seats = seats;
    }

    public List<BookingPreviewResponse.FoodLineItem> getFoods() {
        return foods;
    }

    public void setFoods(List<BookingPreviewResponse.FoodLineItem> foods) {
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
