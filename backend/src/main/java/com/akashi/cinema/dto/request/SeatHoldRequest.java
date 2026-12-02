package com.akashi.cinema.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class SeatHoldRequest {

    @NotNull(message = "Suất chiếu không được để trống")
    private Integer showId;

    @NotEmpty(message = "Vui lòng chọn ít nhất 1 ghế")
    @Size(max = 10, message = "Chỉ có thể chọn tối đa 10 ghế trong một lần giữ")
    private List<@NotNull(message = "Mã ghế không hợp lệ") Integer> seatIds;

    @Size(max = 64, message = "holderToken không hợp lệ")
    private String holderToken;

    public SeatHoldRequest() {
    }

    public SeatHoldRequest(Integer showId, List<Integer> seatIds, String holderToken) {
        this.showId = showId;
        this.seatIds = seatIds;
        this.holderToken = holderToken;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public List<Integer> getSeatIds() {
        return seatIds;
    }

    public void setSeatIds(List<Integer> seatIds) {
        this.seatIds = seatIds;
    }

    public String getHolderToken() {
        return holderToken;
    }

    public void setHolderToken(String holderToken) {
        this.holderToken = holderToken;
    }
}
