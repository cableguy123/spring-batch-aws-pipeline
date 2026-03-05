package com.eob.batch.dto;

import lombok.Data;

@Data
public class OrderDto {
    private String storeCode;
    private String itemCode;
    private int quantity;
    private int unitPrice;
    private int totalPrice;
    private String orderDate;
}
