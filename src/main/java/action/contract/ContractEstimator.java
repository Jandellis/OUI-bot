package action.contract;

import action.reminder.model.Contract;
import action.reminder.model.ContractActionType;
import action.reminder.model.ContractEstimate;
import action.reminder.model.ContractType;
import action.reminder.model.FlexStats;
import action.reminder.model.Profile;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

/** Builds the estimate text for each contract type. No Discord or database access. */
class ContractEstimator {

    private static final Logger logger = LogManager.getLogger("ouiBot");

    /**
     * Entry point for contract offers: picks the right calculation for the contract type and
     * returns the text to display, or an empty string if it can't be estimated.
     */
    String estimate(Contract contract, Profile profile, boolean patreon, List<FlexStats> stats) {
        ContractType type = ContractType.fromName(contract.getName());
        switch (type) {
            case SERVICE_SPECIALIST:
                return completeXText(contract, profile, patreon,
                        profile.getStatus().getTips(), ContractActionType.tips, false, stats);
            case OVERTIME_SPECIALIST:
                return completeXText(contract, profile, patreon,
                        profile.getStatus().getOt(), ContractActionType.overtime, false, stats);
            case SHIFT_SPECIALIST:
            case EXPRESS_CATERING:
                return completeXText(contract, profile, patreon,
                        profile.getStatus().getWork(), ContractActionType.work, false, stats);
            case DOUBLE_SHIFT:
                return completeXText(contract, profile, patreon,
                        profile.getStatus().getWork(), ContractActionType.overtimeWork, false, stats);
            case DOUBLE_TIME_SPECIALIST:
                return earnXText(contract, profile, ContractActionType.overtimeWork, stats);
            case FRONT_OF_HOUSE_SPECIALIST:
                return earnXText(contract, profile, ContractActionType.tipsWork, stats);
            case CORPORATE_RESTRUCTURING:
            case SERVICE_RESTRUCTURING:
                return earnXText(contract, profile, ContractActionType.all, stats);
            case VIP_SERVICE:
                return earnXText(contract, profile, ContractActionType.tips, stats);
            case VIP_CATERING:
                return earnXText(contract, profile, ContractActionType.work, stats);
            case VIP_OVERTIME:
                return earnXText(contract, profile, ContractActionType.overtime, stats);
            default:
                return fallbackText(contract, profile, type, stats);
        }
    }

    /**
     * Handles types with no specific case, using the type's action or else the objective wording.
     * Treats them as "earn $X" contracts.
     */
    private String fallbackText(Contract contract, Profile profile, ContractType type, List<FlexStats> stats) {
        ContractActionType action = type.getAction() != null ? type.getAction() : actionFromObjective(contract);
        if (action == null || action == ContractActionType.tipsWork) {
            logger.info("estimateText - unhandled action type {} for {}", action, contract.getName());
            return "";
        }
        return earnXText(contract, profile, action, stats);
    }

    /**
     * Works out which actions count from the objective text. Returns null if it can't tell.
     */
    private ContractActionType actionFromObjective(Contract contract) {
        String objective = contract.getObjective();
        if (objective.contains("active income")) return ContractActionType.all;
        if (objective.contains("from work and overtime")) return ContractActionType.overtimeWork;
        if (objective.contains("from work") || objective.contains("work shifts")) return ContractActionType.work;
        if (objective.contains("from tips")) return ContractActionType.tips;
        if (objective.contains("from overtime")) return ContractActionType.overtime;
        return null;
    }

    /**
     * Builds the text for "earn $X" contracts: the time based on the player's history, and the
     * time with no missed cooldowns, plus rep per hour for unstarted contracts.
     */
    private String earnXText(Contract contract, Profile profile, ContractActionType type, List<FlexStats> stats) {
        int value = objectiveValue(contract, false);
        if (profile.getOvertimeIncome() < 1 && profile.getWorkIncome() < 1 && profile.getTipsIncome() < 1) {
            return "";
        }
        boolean work = type == ContractActionType.work || type == ContractActionType.overtimeWork
                || type == ContractActionType.tipsWork || type == ContractActionType.all;
        boolean overtime = type == ContractActionType.overtime || type == ContractActionType.overtimeWork
                || type == ContractActionType.all;
        boolean tips = type == ContractActionType.tips || type == ContractActionType.tipsWork
                || type == ContractActionType.all;

        ContractEstimate best = ContractCalculator.estimateFromStart(profile, contract,
                ContractCalculator.reminderTimes(profile), work, overtime, tips);
        int historical = ContractCalculator.estimateFromStart(profile, contract,
                ContractCalculator.historicalReminderTimes(profile, stats), work, overtime, tips).getMin();

        boolean buffed = contract.getWorkBuff() > 1 || contract.getOvertimeBuff() > 1 || contract.getTipsBuff() > 1;

        StringBuilder text = new StringBuilder()
                .append("To earn `$").append(String.format("%,d", value)).append("` from ")
                .append(type.getName())
                .append(ContractFormatter.actionCounts(contract.getActionType(), best))
                .append(buffed ? " with Buffs, " : " **without the buffs**, ")
                .append('\n');
        if (historical > 0) {
            text.append(" - Grind estimate from your last week history **")
                    .append(ContractFormatter.duration(historical)).append("**")
                    .append(ContractFormatter.repPerHour(contract, historical)).append('\n');
        }
        return text.append(" - Grind without missing cooldowns **")
                .append(ContractFormatter.duration(best.getMin())).append("**")
                .append(ContractFormatter.repPerHour(contract, best.getMin()))
                .toString();
    }

    /**
     * Builds the text for "complete X actions" contracts. Adds a minute to work and tips
     * cooldowns on non-Patreon servers. For double shifts, work and overtime run side by side.
     * The time is split between participants.
     */
    String completeXText(Contract contract, Profile profile, boolean patreon, double cooldown,
                         ContractActionType type, boolean remainingOnly, List<FlexStats> stats) {
        int value = objectiveValue(contract, remainingOnly);
        if (!patreon && type != ContractActionType.overtime) {
            cooldown++;
        }
        double minutesPerAction = 1;
        switch (type) {
            case overtime:
                minutesPerAction = cooldown * contract.getOvertimeCoolDown();
                break;
            case work:
                minutesPerAction = cooldown * contract.getWorkCoolDown();
                break;
            case tips:
                minutesPerAction = cooldown * contract.getTipsCoolDown();
                break;
            case overtimeWork:
                // cooldown is the work one here; overtime runs alongside it
                cooldown = cooldown * contract.getWorkCoolDown();
                double overtime = profile.getStatus().getOt() * contract.getOvertimeCoolDown();
                minutesPerAction = (double) cooldown * overtime / (cooldown + overtime);
                break;
        }
        int minutes = (int) Math.round(minutesPerAction * value / contract.participantCount());
        int historical = ContractCalculator.historicalMinutes(stats, contract, type, value);

        StringBuilder text = new StringBuilder()
                .append("To complete `").append(value).append("` ").append(type.getName()).append('\n');
        if (historical > 0) {
            text.append(" - Grind estimate from your last week history **")
                    .append(ContractFormatter.duration(historical)).append("**")
                    .append(ContractFormatter.repPerHour(contract, historical)).append('\n');
        }
        String people = contract.participantCount() > 1
                ? " for " + contract.participantCount() + " people"
                : "";
        return text.append(" - Grind without missing cooldowns").append(people)
                .append(" **").append(ContractFormatter.duration(minutes)).append("**")
                .append(ContractFormatter.repPerHour(contract, minutes))
                .toString();
    }

    /**
     * The amount still to do (total minus progress) for started contracts, otherwise the number
     * in backticks in the objective.
     */
    private static int objectiveValue(Contract contract, boolean remainingOnly) {
        if (remainingOnly || contract.getObjective().contains("/")) {
            return (int) (contract.getTotal() - contract.getProgress());
        }
        return Integer.parseInt(contract.getObjective().split("`")[1].replace(",", "").replace("$", ""));
    }
}