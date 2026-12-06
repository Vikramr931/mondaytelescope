package com.mt.order.service;

import java.math.BigDecimal;

record OrderLine(Long skuId, Long productId, String productName, String size, String color,
                 BigDecimal unitPrice, int quantity) {}