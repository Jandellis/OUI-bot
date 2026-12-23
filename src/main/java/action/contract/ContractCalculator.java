package action.contract;

import action.reminder.ReminderUtils;
import action.reminder.model.Contract;
import action.reminder.model.ContractActionType;
import action.reminder.model.ContractEstimate;
import action.reminder.model.FlexStats;
import action.reminder.model.Profile;
import action.reminder.model.Reminder;
import action.reminder.model.ReminderTimes;

import java.util.List;

/** Time and income maths for contracts. Cooldowns are in minutes. */
final class ContractCalculator {

    private static final int MAX_SECONDS = 14 * 24 * 60 * 60;
    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY;

    private ContractCalculator() {
    }

    static ReminderTimes reminderTimes(Profile profile) {
        ReminderTimes times = new ReminderTimes();
        times.setWork(profile.getStatus().getWork());
        times.setTips(profile.getStatus().getTips());
        times.setOvertime(profile.getStatus().getOt());
        return times;
    }

    /** Cooldowns replaced by the average gap between actions over the player's history. */
    static ReminderTimes historicalReminderTimes(Profile profile, List<FlexStats> stats) {
        ReminderTimes times = reminderTimes(profile);
        if (stats.isEmpty()) {
            return times;
        }
        FlexStats first = stats.get(0);
        FlexStats last = stats.get(stats.size() - 1);
        int work = (int) (last.getWork() - first.getWork());
        int tips = (int) (last.getTips() - first.getTips());
        int overtime = (int) (last.getOvertime() - first.getOvertime());

        if (work > 0) times.setWork((int) Math.round((double) MINUTES_PER_WEEK / work));
        if (tips > 0) times.setTips((int) Math.round((double) MINUTES_PER_WEEK / tips));
        if (overtime > 0) times.setOvertime((int) Math.round((double) MINUTES_PER_WEEK / overtime));
        return times;
    }

    /** Steady-rate estimate for the whole contract total (used for offers). */
    static ContractEstimate estimateFromStart(Profile profile, Contract contract, ReminderTimes times,
                                              boolean work, boolean overtime, boolean tips) {
        double workCooldown = times.getWork() * contract.getWorkCoolDown();
        double overtimeCooldown = times.getOvertime() * contract.getOvertimeCoolDown();
        double tipsCooldown = times.getTips() * contract.getTipsCoolDown();

        double incomePerMin =
                (work ? profile.getWorkIncome() * contract.getWorkBuff() / workCooldown : 0)
                + (overtime ? profile.getOvertimeIncome() * contract.getOvertimeBuff() / overtimeCooldown : 0)
                + (tips ? profile.getTipsIncome() * contract.getTipsBuff() / tipsCooldown : 0);

        ContractEstimate estimate = new ContractEstimate();
        if (incomePerMin <= 0) {
            estimate.setMin(MAX_SECONDS / 60);
            return estimate;
        }
        int remaining = (int) Math.max(0, contract.getTotal() - contract.getProgress());
        int minutes = (int) Math.round(remaining / incomePerMin);
        estimate.setWork((int) Math.round(minutes / workCooldown));
        estimate.setOvertime((int) Math.round(minutes / overtimeCooldown));
        estimate.setTips((int) Math.round(minutes / tipsCooldown));
        estimate.setMin(minutes);
        return estimate;
    }

    /** Second-by-second simulation of the remaining amount, starting from current cooldowns. */
    static ContractEstimate estimateRemaining(Profile profile, Contract contract, ReminderTimes times,
                                              boolean work, boolean overtime, boolean tips) {
        ContractEstimate estimate = new ContractEstimate();
        if (!work && !overtime && !tips) {
            estimate.setMin(MAX_SECONDS / 60);
            return estimate;
        }

        double workLeft = 0;
        double overtimeLeft = 0;
        double tipsLeft = 0;
        long now = System.currentTimeMillis();
        for (Reminder reminder : ReminderUtils.loadReminder(profile.getName())) {
            double seconds = Math.max(0, (reminder.getTime().getTime() - now) / 1000.0);
            switch (reminder.getType()) {
                case work:
                    workLeft = seconds;
                    break;
                case tips:
                    tipsLeft = seconds;
                    break;
                case ot:
                    overtimeLeft = seconds;
                    break;
                default:
                    break;
            }
        }

        double workSeconds = times.getWork() * contract.getWorkCoolDown() * 60;
        double overtimeSeconds = times.getOvertime() * contract.getOvertimeCoolDown() * 60;
        double tipsSeconds = times.getTips() * contract.getTipsCoolDown() * 60;

        long earned = 0;
        int elapsed = 0;
        while (earned < contract.getTotal() - contract.getProgress() && elapsed < MAX_SECONDS) {
            elapsed++;
            if (workLeft > 0) workLeft--;
            if (overtimeLeft > 0) overtimeLeft--;
            if (tipsLeft > 0) tipsLeft--;

            if (work && workLeft <= 0) {
                earned += (long) (profile.getWorkIncome() * contract.getWorkBuff());
                workLeft = workSeconds;
                estimate.addWork();
            }
            if (overtime && overtimeLeft <= 0) {
                earned += (long) (profile.getOvertimeIncome() * contract.getOvertimeBuff());
                overtimeLeft = overtimeSeconds;
                estimate.addOvertime();
            }
            if (tips && tipsLeft <= 0) {
                earned += (long) (profile.getTipsIncome() * contract.getTipsBuff());
                tipsLeft = tipsSeconds;
                estimate.addTips();
            }
        }
        estimate.setMin((int) Math.round(elapsed / 60.0));
        return estimate;
    }

    /** Minutes to do {@code count} actions at the player's historical rate, or -1 if unknown. */
    static int historicalMinutes(List<FlexStats> stats, Contract contract, ContractActionType type, int count) {
        if (stats.isEmpty()) {
            return -1;
        }
        FlexStats first = stats.get(0);
        FlexStats last = stats.get(stats.size() - 1);
        int perDay = 0;
        switch (type) {
            case work:
                perDay = (int) ((last.getWork() - first.getWork()) / contract.getWorkCoolDown() / 7);
                break;
            case tips:
                perDay = (int) ((last.getTips() - first.getTips()) / contract.getTipsCoolDown() / 7);
                break;
            case overtime:
                perDay = (int) ((last.getOvertime() - first.getOvertime()) / contract.getOvertimeCoolDown() / 7);
                break;
            case overtimeWork:
                perDay = (int) ((last.getWork() - first.getWork()) / contract.getWorkCoolDown() / 7)
                        + (int) ((last.getOvertime() - first.getOvertime()) / contract.getOvertimeCoolDown() / 7);
                break;
            default:
                break;
        }
        return perDay > 0 ? (int) Math.round((double) count / perDay * MINUTES_PER_DAY) : -1;
    }

    /** Income for one day with no missed cooldowns. */
    static long dailyMaxIncome(Profile profile, Contract contract, long hourIncome) {
        ReminderTimes times = reminderTimes(profile);
        int work = (int) (MINUTES_PER_DAY / (times.getWork() * contract.getWorkCoolDown()));
        int tips = (int) (MINUTES_PER_DAY / (times.getTips() * contract.getTipsCoolDown()));
        int overtime = (int) (MINUTES_PER_DAY / (times.getOvertime() * contract.getOvertimeCoolDown()));
        return income(profile, contract, work, tips, overtime, hourIncome);
    }

    /** Income for an average day based on history. */
    static long dailyHistoricalIncome(Profile profile, Contract contract, List<FlexStats> stats, long hourIncome) {
        if (stats.isEmpty()) {
            return dailyMaxIncome(profile, contract, hourIncome);
        }
        FlexStats first = stats.get(0);
        FlexStats last = stats.get(stats.size() - 1);
        int work = (int) ((last.getWork() - first.getWork()) / contract.getWorkCoolDown() / 7);
        int tips = (int) ((last.getTips() - first.getTips()) / contract.getTipsCoolDown() / 7);
        int overtime = (int) ((last.getOvertime() - first.getOvertime()) / contract.getOvertimeCoolDown() / 7);
        return income(profile, contract, work, tips, overtime, hourIncome);
    }

    private static long income(Profile profile, Contract contract, int work, int tips, int overtime, long hourIncome) {
        long total = (long) (profile.getWorkIncome() * contract.getWorkBuff() * work);
        total += (long) (profile.getTipsIncome() * contract.getTipsBuff() * tips);
        total += (long) (profile.getOvertimeIncome() * contract.getOvertimeBuff() * overtime);
        total += (long) (hourIncome * contract.getHourIncomeBuff() * 24);
        return total;
    }
}
