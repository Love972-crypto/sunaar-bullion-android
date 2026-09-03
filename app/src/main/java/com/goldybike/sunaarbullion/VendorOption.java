package com.goldybike.sunaarbullion;

import java.util.Objects;

public final class VendorOption {
    public final String vendorId;
    public final String vendorName;

    public VendorOption(String vendorId, String vendorName) {
        this.vendorId = Objects.requireNonNull(vendorId, "vendorId");
        this.vendorName = Objects.requireNonNull(vendorName, "vendorName");
    }

    @Override
    public String toString() {
        return vendorName;
    }
}
