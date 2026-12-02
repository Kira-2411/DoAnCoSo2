package com.akashi.cinema.dto.response;

public class ShowtimeSeatItemResponse {

    private Integer seatId;
    private String label;
    private Integer rowNum;
    private Integer colNum;
    private String seatType;
    private Integer peopleCount;
    private Long price;
    private String status;
    private Boolean heldByMe;

    public ShowtimeSeatItemResponse() {
    }

    public ShowtimeSeatItemResponse(Integer seatId, String label, Integer rowNum, Integer colNum,
                                    String seatType, Integer peopleCount, Long price,
                                    String status, Boolean heldByMe) {
        this.seatId = seatId;
        this.label = label;
        this.rowNum = rowNum;
        this.colNum = colNum;
        this.seatType = seatType;
        this.peopleCount = peopleCount;
        this.price = price;
        this.status = status;
        this.heldByMe = heldByMe;
    }

    public static Builder builder() {
        return new Builder();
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

    public Integer getRowNum() {
        return rowNum;
    }

    public void setRowNum(Integer rowNum) {
        this.rowNum = rowNum;
    }

    public Integer getColNum() {
        return colNum;
    }

    public void setColNum(Integer colNum) {
        this.colNum = colNum;
    }

    public String getSeatType() {
        return seatType;
    }

    public void setSeatType(String seatType) {
        this.seatType = seatType;
    }

    public Integer getPeopleCount() {
        return peopleCount;
    }

    public void setPeopleCount(Integer peopleCount) {
        this.peopleCount = peopleCount;
    }

    public Long getPrice() {
        return price;
    }

    public void setPrice(Long price) {
        this.price = price;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getHeldByMe() {
        return heldByMe;
    }

    public void setHeldByMe(Boolean heldByMe) {
        this.heldByMe = heldByMe;
    }

    public static class Builder {
        private Integer seatId;
        private String label;
        private Integer rowNum;
        private Integer colNum;
        private String seatType;
        private Integer peopleCount;
        private Long price;
        private String status;
        private Boolean heldByMe;

        public Builder seatId(Integer seatId) {
            this.seatId = seatId;
            return this;
        }

        public Builder label(String label) {
            this.label = label;
            return this;
        }

        public Builder rowNum(Integer rowNum) {
            this.rowNum = rowNum;
            return this;
        }

        public Builder colNum(Integer colNum) {
            this.colNum = colNum;
            return this;
        }

        public Builder seatType(String seatType) {
            this.seatType = seatType;
            return this;
        }

        public Builder peopleCount(Integer peopleCount) {
            this.peopleCount = peopleCount;
            return this;
        }

        public Builder price(Long price) {
            this.price = price;
            return this;
        }

        public Builder status(String status) {
            this.status = status;
            return this;
        }

        public Builder heldByMe(Boolean heldByMe) {
            this.heldByMe = heldByMe;
            return this;
        }

        public ShowtimeSeatItemResponse build() {
            return new ShowtimeSeatItemResponse(
                    seatId, label, rowNum, colNum, seatType, peopleCount, price, status, heldByMe
            );
        }
    }
}
