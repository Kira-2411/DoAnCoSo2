package com.akashi.cinema.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class BookingPreviewRequest {

    @NotNull(message = "Suất chiếu không được để trống")
    private Integer showId;

    @NotBlank(message = "Mã giữ ghế không được để trống")
    @Size(max = 64, message = "holderToken không hợp lệ")
    private String holderToken;

    @Valid
    private List<BookingFoodItemRequest> foods;

    @Size(max = 50, message = "Mã khuyến mãi tối đa 50 ký tự")
    private String promoCode;

    public BookingPreviewRequest() {
    }

    public BookingPreviewRequest(Integer showId, String holderToken, List<BookingFoodItemRequest> foods, String promoCode) {
        this.showId = showId;
        this.holderToken = holderToken;
        this.foods = foods;
        this.promoCode = promoCode;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public String getHolderToken() {
        return holderToken;
    }

    public void setHolderToken(String holderToken) {
        this.holderToken = holderToken;
    }

    public List<BookingFoodItemRequest> getFoods() {
        return foods;
    }

    public void setFoods(List<BookingFoodItemRequest> foods) {
        this.foods = foods;
    }

    public String getPromoCode() {
        return promoCode;
    }

    public void setPromoCode(String promoCode) {
        this.promoCode = promoCode;
    }
}
