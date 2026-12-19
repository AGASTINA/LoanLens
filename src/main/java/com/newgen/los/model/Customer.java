package com.newgen.los.model;

import java.time.LocalDate;

public record Customer(
        long customerId,
        String name,
        LocalDate dateOfBirth,
        String mobile,
        String address,
        String kycDetails) {
}
