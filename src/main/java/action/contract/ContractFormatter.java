package action.contract;

import action.reminder.ReminderUtils;
import action.reminder.model.Contract;
import action.reminder.model.ContractActionType;
import action.reminder.model.ContractEstimate;
import action.reminder.model.Profile;
import action.reminder.model.Reward;
import action.reminder.model.RewardType;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns contract numbers into the text shown in embeds. */
final class ContractFormatter {

    // "💰 $1,000"  ->  "💰 ", "$1,000", ""
    // "🎫 2 Coupons"  ->  "🎫 ", "2", " Coupons"
    private static final Pattern REWARD_QUANTITY = Pattern.compile("([^\\d$]*)(\\$?[\\d,]+)(.*)");

    /**
     * Not instantiable: every method is static.
     */
    private ContractFormatter() {
    }

    /**
     * Formats minutes as "1d 2h 3m", "2h 3m" or "3m".
     */
    static String duration(int minutes) {
        if (minutes >= 1440) {
            return (minutes / 1440) + "d " + (minutes % 1440 / 60) + "h " + (minutes % 60) + "m";
        }
        if (minutes >= 60) {
            return (minutes / 60) + "h " + (minutes % 60) + "m";
        }
        return minutes + "m";
    }

    /**
     * Formats how many of each action are needed, e.g. " (2 overtime, 5 work)".
     */
    static String actionCounts(ContractActionType type, ContractEstimate e) {
        switch (type) {
            case tips:
                return " (" + e.getTips() + " tips)";
            case work:
                return " (" + e.getWork() + " work)";
            case overtime:
                return " (" + e.getOvertime() + " overtime)";
            case all:
                return " (" + e.getOvertime() + " overtime, " + e.getWork() + " work, " + e.getTips() + " tips)";
            case overtimeWork:
                return " (" + e.getOvertime() + " overtime, " + e.getWork() + " work)";
            case tipsWork:
                return " (" + e.getWork() + " work, " + e.getTips() + " tips)";
            default:
                return "";
        }
    }

    /** Reputation per hour, shown only for contracts that haven't been started. */
    static String repPerHour(Contract contract, int minutes) {
        if (contract.getProgress() != 0) {
            return "";
        }
        double rate = minutes > 0 ? contract.getRep() / (minutes / 60.0) : 0;
        return " (" + String.format("%.1f", rate) + " rep/hr)";
    }

    /**
     * Builds the "Boost" field: the extra daily income the contract's buffs give, both at the
     * player's usual activity and with no missed cooldowns.
     */
    static String boost(long historical, double historicalPercent, long max, double maxPercent) {
        return String.format(
                " - Grind based on your history `$%,d` or **%.1f%%** %s\n"
                        + " - Grind without missing any cooldowns  `$%,d` or **%.1f%%** %s",
                historical, historicalPercent, trend(historicalPercent),
                max, maxPercent, trend(maxPercent));
    }

    /**
     * Returns "increase" or "decrease" with the matching animated emote.
     */
    private static String trend(double change) {
        return change < 0
                ? "decrease <a:down:1015020716929851453>"
                : "increase <a:up:1015020767244714004>";
    }

    /**
     * Lists each reward with its cash value (approximate for non-cash rewards). Lunch rush
     * values need the player's income from the database.
     */
    static String rewardValues(Iterable<Reward> rewards, Profile profile) {
        StringBuilder text = new StringBuilder();
        for (Reward reward : rewards) {
            long value = 0;
            switch (reward.getType()) {
                case CASH:
                    value = reward.getAmount();
                    break;
                case COUPON:
                    value = reward.getAmount() * 75_000L;
                    break;
                case LUNCH_RUSH:
                    value = reward.getAmount() * ReminderUtils.loadProfileIncome(profile.getName()) * 18;
                    break;
                case GOLDEN_TICKET:
                    value = reward.getAmount() * 1_250_000L;
                    break;
                default:
                    break;
            }
            text.append(" - ")
                    .append(reward.getType().getType())
                    .append(reward.getType() == RewardType.CASH ? "" : " approx: ")
                    .append(String.format("$%,d", value))
                    .append('\n');
        }
        return text.toString();
    }

    /**
     * Lists each participant's share of the rewards and reputation, by their percentage.
     */
    static String participantShares(Contract contract) {
        StringBuilder text = new StringBuilder();
        for (String[] participant : contract.getParticipants()) {
            String userId = participant[0];
            int percent = Integer.parseInt(participant[2]);
            String who = userId.equals("Unclaimed") ? "**Unclaimed**" : "<@" + userId + ">";
            text.append(who).append(" (").append(percent).append("%):\n");

            for (String reward : contract.getRewardList()) {
                appendShare(text, reward, percent);
            }
            double rep = contract.getRep() * (percent / 100.0);
            text.append(" - ⭐ +").append(String.format("%.1f", rep)).append(" Reputation\n\n");
        }
        return text.toString();
    }

    /**
     * Appends one participant's share of a single reward. Lines without a number are skipped.
     */
    private static void appendShare(StringBuilder text, String reward, int percent) {
        Matcher m = REWARD_QUANTITY.matcher(reward.trim());
        if (!m.find()) {
            return;
        }
        int quantity = Integer.parseInt(m.group(2).replace("$", "").replace(",", ""));
        double share = quantity * (percent / 100.0);
        String formatted = m.group(2).contains("$")
                ? "$" + String.format("%,.1f", share)
                : String.format("%.1f", share);
        text.append(" - ").append(m.group(1).trim())
                .append(' ').append(formatted)
                .append(' ').append(m.group(3).trim())
                .append('\n');
    }
}