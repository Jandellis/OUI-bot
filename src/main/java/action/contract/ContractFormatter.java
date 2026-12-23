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

    private static final Pattern REWARD_QUANTITY = Pattern.compile("([^\\d$]*)(\\$?[\\d,]+)(.*)");

    private ContractFormatter() {
    }

    static String duration(int minutes) {
        if (minutes >= 1440) {
            return (minutes / 1440) + "d " + (minutes % 1440 / 60) + "h " + (minutes % 60) + "m";
        }
        if (minutes >= 60) {
            return (minutes / 60) + "h " + (minutes % 60) + "m";
        }
        return minutes + "m";
    }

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

    static String boost(long historical, double historicalPercent, long max, double maxPercent) {
        return String.format(
                " - Grind based on your history `$%,d` or **%.1f%%** %s\n"
                        + " - Grind without missing any cooldowns  `$%,d` or **%.1f%%** %s",
                historical, historicalPercent, trend(historicalPercent),
                max, maxPercent, trend(maxPercent));
    }

    private static String trend(double change) {
        return change < 0
                ? "decrease <a:down:1015020716929851453>"
                : "increase <a:up:1015020767244714004>";
    }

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
