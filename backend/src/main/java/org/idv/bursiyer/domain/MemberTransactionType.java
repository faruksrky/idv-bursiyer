package org.idv.bursiyer.domain;

public enum MemberTransactionType {
    /** Taahhüt edilen burs adedi × aylık burs tutarı (borç). */
    BURS_TAHAKKUK,
    /** Aylık aidat (borç). */
    AIDAT_TAHAKKUK,
    /** Elle girilen burs ödemesi (alacak, burs bakiyesinden düşer). */
    BURS_TAHSILAT,
    /** Elle girilen aidat ödemesi (alacak, aidat bakiyesinden düşer). */
    AIDAT_TAHSILAT,
    /** Eski tahsilatlar: kalemi ayrılmadan toplam bakiyeden düşer. */
    TAHSILAT;

    public boolean isAccrual() {
        return this == BURS_TAHAKKUK || this == AIDAT_TAHAKKUK;
    }

    public String label() {
        return switch (this) {
            case BURS_TAHAKKUK -> "Burs tahakkuku";
            case AIDAT_TAHAKKUK -> "Aidat tahakkuku";
            case BURS_TAHSILAT -> "Burs tahsilatı";
            case AIDAT_TAHSILAT -> "Aidat tahsilatı";
            case TAHSILAT -> "Tahsilat";
        };
    }
}
