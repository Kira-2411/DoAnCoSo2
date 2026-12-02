package com.akashi.cinema.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class BookingFoodItemRequest {

    @NotNull(message = "Mã món ăn không được để trống")
    private Integer foodId;

    @NotNull(message = "Số lượng không được để trống")
    @Min(value = 1, message = "Số lượng tối thiểu là 1")
    @Max(value = 20, message = "Số lượng tối đa mỗi món là 20")
    private Integer quantity;

    public BookingFoodItemRequest() {
    }

    public BookingFoodItemRequest(Integer foodId, Integer quantity) {
        this.foodId = foodId;
        this.quantity = quantity;
    }

    public Integer getFoodId() {
        return foodId;
    }

    public void setFoodId(Integer foodId) {
        this.foodId = foodId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
