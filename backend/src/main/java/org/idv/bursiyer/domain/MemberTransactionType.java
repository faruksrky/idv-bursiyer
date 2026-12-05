package org.idv.bursiyer.domain;

public enum MemberTransactionType {
    /** Taahhüt edilen burs adedi × aylık burs tutarı (borç). */
    BURS_TAHAKKUK,
    /** Aylık aidat (borç). */
    AIDAT_TAHAKKUK,
    /** Elle girilen ödeme (alacak, bakiyeden düşer). */
    TAHSILAT;

    public boolean isAccrual() {
        return this != TAHSILAT;
    }

    public String label() {
        return switch (this) {
            case BURS_TAHAKKUK -> "Burs tahakkuku";
            case AIDAT_TAHAKKUK -> "Aidat tahakkuku";
            case TAHSILAT -> "Tahsilat";
        };
    }
}
