package com.concrete.c8_concrete_quote_engine.service;

import com.concrete.c8_concrete_quote_engine.config.PricingProperties;
import com.concrete.c8_concrete_quote_engine.dto.LoanPaymentOption;
import com.concrete.c8_concrete_quote_engine.dto.QuoteRequest;
import com.concrete.c8_concrete_quote_engine.dto.QuoteResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ConcreteCalculatorService {

    private final PricingProperties pricing;
    private static final BigDecimal TWENTY_SEVEN = new BigDecimal("27");
    private static final BigDecimal TWELVE = new BigDecimal("12");
    private static final BigDecimal QUARTER_YARD = new BigDecimal("0.25");
    private static final BigDecimal CONCRETE_DENSITY_LBS_PER_CU_FT = new BigDecimal("150");
    private static final BigDecimal TONS_TO_LBS = new BigDecimal("2000");

    public ConcreteCalculatorService(PricingProperties pricing) {
        this.pricing = pricing;
    }

    public QuoteResponse calculateQuote(QuoteRequest request) {
        // 1. Area calculation
        BigDecimal areaSqFt = request.lengthFeet().multiply(request.widthFeet());

        // 2. Raw Cubic Yards: (L * W * (T/12)) / 27
        BigDecimal thicknessFeet = request.thicknessInches().divide(TWELVE, MathContext.DECIMAL128);
        BigDecimal volumeCubicFeet = areaSqFt.multiply(thicknessFeet);
        BigDecimal rawCubicYards = volumeCubicFeet.divide(TWENTY_SEVEN, MathContext.DECIMAL128);

        // 3. Apply Waste
        BigDecimal wasteFactor = request.customWasteFactor() != null 
                ? request.customWasteFactor() 
                : pricing.getDefaultWasteFactor();
        BigDecimal yardsWithWaste = rawCubicYards.multiply(BigDecimal.ONE.add(wasteFactor));

        // 4. Round UP to nearest 0.25 yard
        BigDecimal billedYards = yardsWithWaste.divide(QUARTER_YARD, 0, RoundingMode.CEILING)
                .multiply(QUARTER_YARD);

        // 5. Mix Grade & Price Calculation
        int mixGradePsi = request.mixGradePsi() != null ? request.mixGradePsi() : 2500;
        BigDecimal gradeSurchargePerYard = pricing.getMixGrades().getOrDefault(mixGradePsi, BigDecimal.ZERO);
        BigDecimal effectivePricePerYard = pricing.getConcretePricePerYard().add(gradeSurchargePerYard);
        
        BigDecimal concreteSubtotal = billedYards.multiply(effectivePricePerYard)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal mixGradeSurcharge = billedYards.multiply(gradeSurchargePerYard)
                .setScale(2, RoundingMode.HALF_UP);

        // 6. Surface Finish Surcharge Calculation
        String surfaceFinish = request.surfaceFinish() != null && !request.surfaceFinish().isBlank() 
                ? request.surfaceFinish().toUpperCase() 
                : "BROOM";
        BigDecimal finishPricePerSqFt = pricing.getSurfaceFinishes().getOrDefault(surfaceFinish, BigDecimal.ZERO);
        BigDecimal surfaceFinishSurcharge = areaSqFt.multiply(finishPricePerSqFt)
                .setScale(2, RoundingMode.HALF_UP);

        // 7. Reinforcement Surcharge Calculation
        String reinforcementType = request.reinforcementType() != null && !request.reinforcementType().isBlank()
                ? request.reinforcementType().toUpperCase()
                : "NONE";
        BigDecimal reinforcementPricePerSqFt = pricing.getReinforcements().getOrDefault(reinforcementType, BigDecimal.ZERO);
        BigDecimal reinforcementSurcharge = areaSqFt.multiply(reinforcementPricePerSqFt)
                .setScale(2, RoundingMode.HALF_UP);

        // 8. Vapor Barrier Surcharge Calculation
        boolean vaporBarrier = Boolean.TRUE.equals(request.vaporBarrier());
        BigDecimal vaporBarrierSurcharge = vaporBarrier
                ? areaSqFt.multiply(pricing.getVaporBarrierPricePerSqFt()).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        // 9. Pumping Surcharge Calculation
        String pumpingMethod = request.pumpingMethod() != null && !request.pumpingMethod().isBlank()
                ? request.pumpingMethod().toUpperCase()
                : "NONE";
        PricingProperties.PumpingMethodConfig pumpConfig = pricing.getPumpingMethods().getOrDefault(
                pumpingMethod,
                new PricingProperties.PumpingMethodConfig(BigDecimal.ZERO, BigDecimal.ZERO)
        );
        BigDecimal pumpingSurcharge = pumpConfig.getBaseFee()
                .add(billedYards.multiply(pumpConfig.getPerYardFee()))
                .setScale(2, RoundingMode.HALF_UP);

        // 10. Long-Distance Haul Surcharge Calculation
        Integer haulDistanceFeet = request.haulDistanceFeet();
        BigDecimal haulSurcharge;
        if (haulDistanceFeet != null && haulDistanceFeet > pricing.getLongDistanceHaulThresholdFeet()) {
            haulSurcharge = areaSqFt.multiply(pricing.getLongDistanceHaulFeePerSqFt())
                    .setScale(2, RoundingMode.HALF_UP);
        } else {
            haulSurcharge = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // 11. Subgrade Excavation Calculation
        BigDecimal excavationDepthInches = request.excavationDepthInches();
        BigDecimal excavationCubicYards;
        BigDecimal excavationSurcharge;
        if (excavationDepthInches != null && excavationDepthInches.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal excavationDepthFeet = excavationDepthInches.divide(TWELVE, MathContext.DECIMAL128);
            BigDecimal excavationVolumeCuFt = areaSqFt.multiply(excavationDepthFeet);
            excavationCubicYards = excavationVolumeCuFt.divide(TWENTY_SEVEN, MathContext.DECIMAL128)
                    .setScale(4, RoundingMode.HALF_UP);
            excavationSurcharge = excavationCubicYards.multiply(pricing.getExcavationPricePerCubicYard())
                    .setScale(2, RoundingMode.HALF_UP);
        } else {
            excavationCubicYards = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            excavationSurcharge = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // 12. Demolition & Haul-Away Calculation
        BigDecimal demolitionSqFt = request.demolitionSqFt();
        BigDecimal demolitionThicknessInches = request.demolitionThicknessInches();
        BigDecimal demolitionTonnage;
        BigDecimal demolitionSurcharge;
        if (demolitionSqFt != null && demolitionSqFt.compareTo(BigDecimal.ZERO) > 0
                && demolitionThicknessInches != null && demolitionThicknessInches.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal demoThicknessFeet = demolitionThicknessInches.divide(TWELVE, MathContext.DECIMAL128);
            BigDecimal demoVolumeCuFt = demolitionSqFt.multiply(demoThicknessFeet);
            BigDecimal demoWeightLbs = demoVolumeCuFt.multiply(CONCRETE_DENSITY_LBS_PER_CU_FT);
            demolitionTonnage = demoWeightLbs.divide(TONS_TO_LBS, MathContext.DECIMAL128)
                    .setScale(4, RoundingMode.HALF_UP);

            BigDecimal demoBreakingCost = demolitionSqFt.multiply(pricing.getDemoPricePerSqFt());
            BigDecimal demoDisposalCost = demolitionTonnage.multiply(pricing.getDemoDisposalPricePerTon());
            demolitionSurcharge = demoBreakingCost.add(demoDisposalCost).setScale(2, RoundingMode.HALF_UP);
        } else {
            demolitionTonnage = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            demolitionSurcharge = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // 13. Aggregate Base (Class 2 AB) Calculation
        BigDecimal aggregateBaseDepthInches = request.aggregateBaseDepthInches();
        BigDecimal aggregateBaseCubicYards;
        BigDecimal aggregateBaseSurcharge;
        if (aggregateBaseDepthInches != null && aggregateBaseDepthInches.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal abDepthFeet = aggregateBaseDepthInches.divide(TWELVE, MathContext.DECIMAL128);
            BigDecimal abVolumeCuFt = areaSqFt.multiply(abDepthFeet);
            aggregateBaseCubicYards = abVolumeCuFt.divide(TWENTY_SEVEN, MathContext.DECIMAL128)
                    .setScale(4, RoundingMode.HALF_UP);
            aggregateBaseSurcharge = aggregateBaseCubicYards.multiply(pricing.getAggregateBasePricePerCubicYard())
                    .setScale(2, RoundingMode.HALF_UP);
        } else {
            aggregateBaseCubicYards = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            aggregateBaseSurcharge = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // 14. Subgrade Compaction Calculation
        boolean compactionRequired = Boolean.TRUE.equals(request.compactionRequired());
        BigDecimal compactionSurcharge = compactionRequired
                ? areaSqFt.multiply(pricing.getCompactionPricePerSqFt()).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        // 15. Short-Load Fee
        BigDecimal shortLoadFee = billedYards.compareTo(pricing.getShortLoadThreshold()) < 0
                ? pricing.getShortLoadFee()
                : BigDecimal.ZERO;
        shortLoadFee = shortLoadFee.setScale(2, RoundingMode.HALF_UP);

        // 16. Total Cost
        BigDecimal totalCost = concreteSubtotal
                .add(surfaceFinishSurcharge)
                .add(reinforcementSurcharge)
                .add(vaporBarrierSurcharge)
                .add(pumpingSurcharge)
                .add(haulSurcharge)
                .add(excavationSurcharge)
                .add(demolitionSurcharge)
                .add(aggregateBaseSurcharge)
                .add(compactionSurcharge)
                .add(shortLoadFee);

        // 17. Financing Options
        List<LoanPaymentOption> financingOptions = pricing.getLoanOptions().stream()
                .map(option -> calculateLoanOption(totalCost, option.termMonths(), option.annualRate()))
                .collect(Collectors.toList());

        return new QuoteResponse(
            rawCubicYards.setScale(4, RoundingMode.HALF_UP),
            yardsWithWaste.setScale(4, RoundingMode.HALF_UP),
            billedYards.setScale(2, RoundingMode.HALF_UP),
            mixGradePsi,
            mixGradeSurcharge,
            surfaceFinish,
            surfaceFinishSurcharge,
            reinforcementType,
            reinforcementSurcharge,
            vaporBarrier,
            vaporBarrierSurcharge,
            pumpingMethod,
            pumpingSurcharge,
            haulDistanceFeet,
            haulSurcharge,
            excavationDepthInches,
            excavationCubicYards,
            excavationSurcharge,
            demolitionSqFt,
            demolitionThicknessInches,
            demolitionTonnage,
            demolitionSurcharge,
            aggregateBaseDepthInches,
            aggregateBaseCubicYards,
            aggregateBaseSurcharge,
            compactionRequired,
            compactionSurcharge,
            concreteSubtotal,
            shortLoadFee,
            totalCost,
            financingOptions
        );
    }

    private LoanPaymentOption calculateLoanOption(BigDecimal principal, int termMonths, BigDecimal annualRate) {
        BigDecimal monthlyRate = annualRate.divide(new BigDecimal("12"), MathContext.DECIMAL128);
        BigDecimal monthlyPayment;
        BigDecimal totalInterest;

        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            monthlyPayment = principal.divide(new BigDecimal(termMonths), 2, RoundingMode.HALF_UP);
            totalInterest = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        } else {
            // M = P [ r(1 + r)^n ] / [ (1 + r)^n – 1 ]
            BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate);
            BigDecimal onePlusRPowerN = onePlusR.pow(termMonths, MathContext.DECIMAL128);
            
            BigDecimal numerator = principal.multiply(monthlyRate).multiply(onePlusRPowerN);
            BigDecimal denominator = onePlusRPowerN.subtract(BigDecimal.ONE);
            
            monthlyPayment = numerator.divide(denominator, 2, RoundingMode.HALF_UP);
            BigDecimal totalPayment = monthlyPayment.multiply(new BigDecimal(termMonths));
            totalInterest = totalPayment.subtract(principal).setScale(2, RoundingMode.HALF_UP);
        }

        return new LoanPaymentOption(termMonths, annualRate, monthlyPayment, totalInterest);
    }
}
