package com.akashi.cinema.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "booking_foods",
        uniqueConstraints = @UniqueConstraint(name = "uk_booking_foods_booking_food", columnNames = {"booking_id", "food_id"})
)
public class BookingFood {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id", nullable = false)
    private Food food;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", nullable = false)
    private Long unitPrice;

    public BookingFood() {
    }

    public BookingFood(Integer id, Booking booking, Food food, Integer quantity, Long unitPrice) {
        this.id = id;
        this.booking = booking;
        this.food = food;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Booking getBooking() {
        return booking;
    }

    public void setBooking(Booking booking) {
        this.booking = booking;
    }

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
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

    public static class Builder {
        private Integer id;
        private Booking booking;
        private Food food;
        private Integer quantity;
        private Long unitPrice;

        public Builder id(Integer id) {
            this.id = id;
            return this;
        }

        public Builder booking(Booking booking) {
            this.booking = booking;
            return this;
        }

        public Builder food(Food food) {
            this.food = food;
            return this;
        }

        public Builder quantity(Integer quantity) {
            this.quantity = quantity;
            return this;
        }

        public Builder unitPrice(Long unitPrice) {
            this.unitPrice = unitPrice;
            return this;
        }

        public BookingFood build() {
            return new BookingFood(id, booking, food, quantity, unitPrice);
        }
    }
}
