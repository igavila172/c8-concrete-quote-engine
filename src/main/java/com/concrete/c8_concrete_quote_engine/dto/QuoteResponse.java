package com.concrete.c8_concrete_quote_engine.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record QuoteResponse(
    BigDecimal rawCubicYards,
    BigDecimal yardsWithWaste,
    BigDecimal billedYards,
    Integer mixGradePsi,
    BigDecimal mixGradeSurcharge,
    String surfaceFinish,
    BigDecimal surfaceFinishSurcharge,
    String reinforcementType,
    BigDecimal reinforcementSurcharge,
    Boolean vaporBarrier,
    BigDecimal vaporBarrierSurcharge,
    String pumpingMethod,
    BigDecimal pumpingSurcharge,
    Integer haulDistanceFeet,
    BigDecimal haulSurcharge,
    BigDecimal excavationDepthInches,
    BigDecimal excavationCubicYards,
    BigDecimal excavationSurcharge,
    BigDecimal demolitionSqFt,
    BigDecimal demolitionThicknessInches,
    BigDecimal demolitionTonnage,
    BigDecimal demolitionSurcharge,
    BigDecimal aggregateBaseDepthInches,
    BigDecimal aggregateBaseCubicYards,
    BigDecimal aggregateBaseSurcharge,
    Boolean compactionRequired,
    BigDecimal compactionSurcharge,
    BigDecimal concreteSubtotal,
    BigDecimal shortLoadFee,
    BigDecimal totalCost,
    List<LoanPaymentOption> financingOptions
) {
    public QuoteResponse(
        BigDecimal rawCubicYards,
        BigDecimal yardsWithWaste,
        BigDecimal billedYards,
        BigDecimal concreteSubtotal,
        BigDecimal shortLoadFee,
        BigDecimal totalCost,
        List<LoanPaymentOption> financingOptions
    ) {
        this(
            rawCubicYards,
            yardsWithWaste,
            billedYards,
            2500,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            "BROOM",
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            "NONE",
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            false,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            "NONE",
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            null,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            null,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            null,
            null,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            null,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            false,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            concreteSubtotal,
            shortLoadFee,
            totalCost,
            financingOptions
        );
    }
}
